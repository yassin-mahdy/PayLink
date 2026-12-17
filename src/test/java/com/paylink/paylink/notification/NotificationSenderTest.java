package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotificationSenderTest {

    private final AtomicInteger attempts = new AtomicInteger();

    @Test
    void deliversOnTheFirstAttempt() {
        NotificationSender sender = new NotificationSender((phone, message) -> attempts.incrementAndGet());

        assertEquals(NotificationStatus.DELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(1, attempts.get());
    }

    @Test
    void retriesAndStopsAfterTheFirstSuccess() {
        NotificationSender sender = new NotificationSender((phone, message) -> {
            if (attempts.incrementAndGet() <= 2) {
                throw new SmsDeliveryException("provider busy");
            }
        });

        assertEquals(NotificationStatus.DELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(3, attempts.get());
    }

    @Test
    void marksUndeliveredWhenTheThreeRetriesAlsoFail() {
        NotificationSender sender = new NotificationSender((phone, message) -> {
            attempts.incrementAndGet();
            throw new SmsDeliveryException("provider down");
        });

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(4, attempts.get());
    }

    @Test
    void neverThrowsEvenWhenTheProviderFailsInAnUnexpectedWay() {
        NotificationSender sender = new NotificationSender((phone, message) -> {
            throw new IllegalStateException("connection reset");
        });

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendSms("01012345678", "hello"));
    }
}
