package com.paylink.paylink.notification;

/**
 * Sends an SMS and retries when the provider fails (US-23).
 *
 * It never throws. If the provider is down the result is UNDELIVERED, so the payment that asked
 * for the message is never affected (US-22 AC3, hard case 5).
 *
 * "Retried 3 times" is read as the first attempt plus 3 retries, so 4 attempts in total. The
 * requirements leave this open (Q-11), so RETRIES is the one number to change if the answer is
 * different. There is no waiting between attempts yet: the delay belongs to the later queue work.
 */
public class NotificationSender {

    static final int RETRIES = 3;

    private final SmsGateway gateway;

    public NotificationSender(SmsGateway gateway) {
        this.gateway = gateway;
    }

    public NotificationStatus sendSms(String phoneNumber, String message) {
        for (int attempt = 0; attempt <= RETRIES; attempt++) {
            try {
                gateway.send(phoneNumber, message);
                return NotificationStatus.DELIVERED;
            } catch (RuntimeException e) {
                // the provider failed: try again until the retries are used up
            }
        }
        return NotificationStatus.UNDELIVERED;
    }
}
