package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotificationChannelsTest {

    private static final SmsGateway SMS_OK = (phone, message) -> { };
    private static final EmailGateway EMAIL_OK = (address, subject, body) -> { };
    private static final PushGateway PUSH_OK = (token, title, message) -> { };

    private final List<Duration> waits = new ArrayList<>();
    private final AtomicInteger attempts = new AtomicInteger();
    private final Duration delay = Duration.ofSeconds(5);

    private NotificationSender sender(SmsGateway sms, EmailGateway email, PushGateway push) {
        return new NotificationSender(sms, email, push, waits::add, delay);
    }

    @Test
    void emailIsDeliveredOnTheFirstAttemptWithItsSubjectAndBody() {
        List<String> sent = new ArrayList<>();
        NotificationSender sender = sender(SMS_OK,
                (address, subject, body) -> sent.add(address + "|" + subject + "|" + body), PUSH_OK);

        assertEquals(NotificationStatus.DELIVERED, sender.sendEmail("a@b.com", "Paid", "Your payment is done"));
        assertEquals(List.of("a@b.com|Paid|Your payment is done"), sent);
        assertEquals(0, waits.size());
    }

    @Test
    void emailIsRetriedThreeTimesThenUndelivered() {
        NotificationSender sender = sender(SMS_OK, (address, subject, body) -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("provider down");
        }, PUSH_OK);

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendEmail("a@b.com", "Paid", "text"));
        assertEquals(4, attempts.get());
        assertEquals(3, waits.size());
    }

    @Test
    void pushIsDeliveredOnTheThirdAttempt() {
        NotificationSender sender = sender(SMS_OK, EMAIL_OK, (token, title, message) -> {
            if (attempts.incrementAndGet() <= 2) {
                throw new IllegalStateException("busy");
            }
        });

        assertEquals(NotificationStatus.DELIVERED, sender.sendPush("device-1", "Paid", "Your payment is done"));
        assertEquals(3, attempts.get());
        assertEquals(2, waits.size());
    }

    @Test
    void aPushFailureOfAnyKindNeverEscapes() {
        NotificationSender sender = sender(SMS_OK, EMAIL_OK, (token, title, message) -> {
            throw new IllegalArgumentException("bad token");
        });

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendPush("device-1", "Paid", "text"));
    }

    @Test
    void anSmsOutageDoesNotStopEmailOrPush() {
        NotificationSender sender = sender((phone, message) -> {
            throw new SmsDeliveryException("sms provider down");
        }, EMAIL_OK, PUSH_OK);

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendSms("01012345678", "text"));
        assertEquals(NotificationStatus.DELIVERED, sender.sendEmail("a@b.com", "Paid", "text"));
        assertEquals(NotificationStatus.DELIVERED, sender.sendPush("device-1", "Paid", "text"));
    }

    @Test
    void emailAndPushNeedAGatewayToBeConfigured() {
        NotificationSender smsOnly = new NotificationSender(SMS_OK);

        assertThrows(IllegalStateException.class, () -> smsOnly.sendEmail("a@b.com", "Paid", "text"));
        assertThrows(IllegalStateException.class, () -> smsOnly.sendPush("device-1", "Paid", "text"));
    }
}