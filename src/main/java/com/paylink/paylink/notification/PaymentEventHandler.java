package com.paylink.paylink.notification;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns a payment event into messages (US-22). It never throws because of a delivery problem, so a
 * notification can never affect a payment. The same event id is handled once; the ids are kept in
 * memory only, so after a restart a repeated event can send a message again.
 */
public class PaymentEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentEventHandler.class);
    private static final String TITLE = "PayLink payment update";

    private final NotificationSender sender;
    private final RecipientDirectory directory;
    private final Set<String> handledEvents = ConcurrentHashMap.newKeySet();

    public PaymentEventHandler(NotificationSender sender, RecipientDirectory directory) {
        this.sender = sender;
        this.directory = directory;
    }

    public void handle(PaymentEvent event) {
        String message = messageFor(event);
        if (message == null) {
            return;
        }
        if (!handledEvents.add(event.eventId())) {
            return;
        }
        Optional<Recipient> recipient = directory.find(event.customerId());
        if (recipient.isEmpty()) {
            LOG.warn("No contact details for customer {}; payment {} was not notified",
                    event.customerId(), event.paymentReference());
            return;
        }
        Recipient contact = recipient.get();
        if (contact.phoneNumber() != null) {
            report(event, "SMS", sender.sendSms(contact.phoneNumber(), message));
        }
        if (contact.deviceToken() != null) {
            report(event, "push", sender.sendPush(contact.deviceToken(), TITLE, message));
        }
        if (contact.email() != null) {
            report(event, "email", sender.sendEmail(contact.email(), TITLE, message));
        }
    }

    private static String messageFor(PaymentEvent event) {
        return switch (event.eventType()) {
            case PaymentEvent.COMPLETED -> MessageTemplates.completed(event.paymentReference(), event.amount());
            case PaymentEvent.FAILED -> MessageTemplates.failed(event.paymentReference(),
                    event.reason() == null ? "not specified" : event.reason());
            case PaymentEvent.UNKNOWN -> MessageTemplates.unknown(event.paymentReference());
            default -> null;
        };
    }

    private static void report(PaymentEvent event, String channel, NotificationStatus status) {
        if (status == NotificationStatus.UNDELIVERED) {
            LOG.warn("The {} for payment {} could not be delivered", channel, event.paymentReference());
        }
    }
}
