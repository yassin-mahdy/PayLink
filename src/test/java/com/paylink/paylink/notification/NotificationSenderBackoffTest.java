package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotificationSenderBackoffTest {

    private final List<Duration> waits = new ArrayList<>();
    private final AtomicInteger attempts = new AtomicInteger();
    private final Duration delay = Duration.ofSeconds(5);

    @Test
    void waitsOnceBetweenAFailureAndTheNextSuccess() {
        NotificationSender sender = new NotificationSender((phone, message) -> {
            if (attempts.incrementAndGet() == 1) {
                throw new SmsDeliveryException("busy");
            }
        }, waits::add, delay);

        assertEquals(NotificationStatus.DELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(List.of(delay), waits);
    }

    @Test
    void waitsBetweenAttemptsButNotAfterTheLastOne() {
        NotificationSender sender = new NotificationSender((phone, message) -> {
            throw new SmsDeliveryException("down");
        }, waits::add, delay);

        assertEquals(NotificationStatus.UNDELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(3, waits.size());
    }

    @Test
    void doesNotWaitWhenTheFirstAttemptWorks() {
        NotificationSender sender = new NotificationSender((phone, message) -> { }, waits::add, delay);

        assertEquals(NotificationStatus.DELIVERED, sender.sendSms("01012345678", "hello"));
        assertEquals(0, waits.size());
    }
}