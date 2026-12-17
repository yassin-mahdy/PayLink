package com.paylink.paylink.notification;

import java.math.BigDecimal;

/** The texts of the messages a customer receives (US-22 AC4). */
public final class MessageTemplates {

    private MessageTemplates() {
    }

    public static String completed(String paymentReference, BigDecimal amount) {
        return "PayLink: your payment " + paymentReference + " of " + amount.toPlainString()
                + " EGP was completed.";
    }

    public static String failed(String paymentReference, String reason) {
        return "PayLink: your payment " + paymentReference + " failed. Reason: " + reason;
    }
}
