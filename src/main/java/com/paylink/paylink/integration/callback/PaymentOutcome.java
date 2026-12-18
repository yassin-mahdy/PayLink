package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.api.BillerOutcome;

/**
 * What Integration tells Payments. Integration never changes a payment itself.
 * The fields match the PaymentResult that Payments proposed.
 */
public record PaymentOutcome(
        String paymentReference,
        BillerOutcome outcome,
        String billerTransactionReference,
        String errorCode,
        String message,
        Source source,
        String externalEventId) {

    public enum Source {
        CALLBACK,
        STATUS_CHECK,
        SETTLEMENT
    }
}
