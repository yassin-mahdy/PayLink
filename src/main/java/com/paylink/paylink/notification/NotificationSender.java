package com.paylink.paylink.notification;

import java.time.Duration;

/**
 * Sends an SMS, an email or a push notification and retries when the provider fails (US-23).
 *
 * It never throws because of a provider failure. If the provider is down the result is UNDELIVERED,
 * so the payment that asked for the message is never affected (US-22 AC3, hard case 5). The three
 * channels are independent: an SMS outage does not stop email or push.
 *
 * "Retried 3 times" is read as the first attempt plus 3 retries, so 4 attempts in total. The
 * requirements leave this open (Q-11), so RETRIES is the one number to change if the answer is
 * different. Between attempts it waits for the given delay, and never after the last attempt.
 */
public class NotificationSender {

    static final int RETRIES = 3;

    private final SmsGateway smsGateway;
    private final EmailGateway emailGateway;
    private final PushGateway pushGateway;
    private final Sleeper sleeper;
    private final Duration delay;

    /** SMS only, no waiting between attempts. */
    public NotificationSender(SmsGateway gateway) {
        this(gateway, duration -> { }, Duration.ZERO);
    }

    /** SMS only. */
    public NotificationSender(SmsGateway gateway, Sleeper sleeper, Duration delay) {
        this(gateway, null, null, sleeper, delay);
    }

    public NotificationSender(SmsGateway smsGateway, EmailGateway emailGateway, PushGateway pushGateway,
            Sleeper sleeper, Duration delay) {
        this.smsGateway = smsGateway;
        this.emailGateway = emailGateway;
        this.pushGateway = pushGateway;
        this.sleeper = sleeper;
        this.delay = delay;
    }

    public NotificationStatus sendSms(String phoneNumber, String message) {
        return deliver(() -> smsGateway.send(phoneNumber, message));
    }

    public NotificationStatus sendEmail(String address, String subject, String body) {
        if (emailGateway == null) {
            throw new IllegalStateException("No email gateway is configured");
        }
        return deliver(() -> emailGateway.send(address, subject, body));
    }

    public NotificationStatus sendPush(String deviceToken, String title, String message) {
        if (pushGateway == null) {
            throw new IllegalStateException("No push gateway is configured");
        }
        return deliver(() -> pushGateway.send(deviceToken, title, message));
    }

    private NotificationStatus deliver(Runnable send) {
        for (int attempt = 0; attempt <= RETRIES; attempt++) {
            try {
                send.run();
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