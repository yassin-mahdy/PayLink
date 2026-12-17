package com.paylink.paylink.notification;

import java.time.Duration;

/**
 * Sends an SMS and retries when the provider fails (US-23).
 *
 * It never throws. If the provider is down the result is UNDELIVERED, so the payment that asked
 * for the message is never affected (US-22 AC3, hard case 5).
 *
 * "Retried 3 times" is read as the first attempt plus 3 retries, so 4 attempts in total. The
 * requirements leave this open (Q-11), so RETRIES is the one number to change if the answer is
 * different. Between attempts it waits for the given delay, and never after the last attempt.
 */
public class NotificationSender {

    static final int RETRIES = 3;

    private final SmsGateway gateway;
    private final Sleeper sleeper;
    private final Duration delay;

    /** No waiting between attempts. */
    public NotificationSender(SmsGateway gateway) {
        this(gateway, duration -> { }, Duration.ZERO);
    }

    public NotificationSender(SmsGateway gateway, Sleeper sleeper, Duration delay) {
        this.gateway = gateway;
        this.sleeper = sleeper;
        this.delay = delay;
    }

    public NotificationStatus sendSms(String phoneNumber, String message) {
        for (int attempt = 0; attempt <= RETRIES; attempt++) {
            try {
                gateway.send(phoneNumber, message);
                return NotificationStatus.DELIVERED;
            } catch (RuntimeException e) {
                // the provider failed: wait, then try again until the retries are used up
                if (attempt < RETRIES) {
                    sleeper.sleep(delay);
                }
            }
        }
        return NotificationStatus.UNDELIVERED;
    }
}