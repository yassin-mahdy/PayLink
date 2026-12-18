package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PaymentEventHandlerTest {

    private static final Recipient ALL_CHANNELS = new Recipient("01000000000", "nour@example.com", "device-1");

    private final List<String> sms = new ArrayList<>();
    private final List<String> push = new ArrayList<>();
    private final List<String> email = new ArrayList<>();
    private Optional<Recipient> recipient = Optional.of(ALL_CHANNELS);
    private boolean smsDown = false;

    private final NotificationSender sender = new NotificationSender(
            (phone, message) -> {
                if (smsDown) {
                    throw new SmsDeliveryException("provider down");
                }
                sms.add(message);
            },
            (address, subject, body) -> email.add(body),
            (token, title, message) -> push.add(message),
            duration -> { },
            Duration.ZERO);

    private final PaymentEventHandler handler = new PaymentEventHandler(sender, customerId -> recipient);

    private static PaymentEvent completed(String eventId) {
        return new PaymentEvent(eventId, "PaymentCompleted", "PAY-1", 1001L, "ELECTROCO",
                new BigDecimal("350.00"), null);
    }

    @Test
    void aCompletedPaymentSendsSmsPushAndEmail() {
        handler.handle(completed("EVT-1"));

        String expected = MessageTemplates.completed("PAY-1", new BigDecimal("350.00"));
        assertEquals(List.of(expected), sms);
        assertEquals(List.of(expected), push);
        assertEquals(List.of(expected), email);
    }

    @Test
    void aFailedPaymentSaysWhy() {
        handler.handle(new PaymentEvent("EVT-2", "PaymentFailed", "PAY-2", 1001L, "AQUACO", null,
                "Biller refused the payment"));

        assertEquals(List.of(MessageTemplates.failed("PAY-2", "Biller refused the payment")), sms);
    }

    @Test
    void anUnknownPaymentTellsTheCustomerItIsStillProcessing() {
        handler.handle(new PaymentEvent("EVT-3", "PaymentUnknown", "PAY-3", 1001L, "ELECTROCO", null, null));

        assertEquals(List.of(MessageTemplates.unknown("PAY-3")), sms);
    }

    @Test
    void theSameEventTwiceSendsOneMessage() {
        handler.handle(completed("EVT-1"));
        handler.handle(completed("EVT-1"));

        assertEquals(1, sms.size());
    }

    @Test
    void anEventTypeNobodyAsksForIsIgnored() {
        handler.handle(new PaymentEvent("EVT-4", "SettlementFileReceived", "PAY-4", 1001L, "ELECTROCO", null, null));

        assertTrue(sms.isEmpty());
        assertTrue(push.isEmpty());
    }

    @Test
    void aCustomerWithoutContactDetailsIsSkippedWithoutAnError() {
        recipient = Optional.empty();

        assertDoesNotThrow(() -> handler.handle(completed("EVT-5")));
        assertTrue(sms.isEmpty());
    }

    @Test
    void anSmsOutageDoesNotStopPushOrEmailAndNothingIsThrown() {
        smsDown = true;

        assertDoesNotThrow(() -> handler.handle(completed("EVT-6")));
        assertTrue(sms.isEmpty());
        assertEquals(1, push.size());
        assertEquals(1, email.size());
    }
}
