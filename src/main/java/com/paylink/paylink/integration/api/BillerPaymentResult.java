package com.paylink.paylink.integration.api;

public record BillerPaymentResult(
        BillerOutcome outcome,
        String billerTransactionReference,
        String errorCode,
        String message) {
}
