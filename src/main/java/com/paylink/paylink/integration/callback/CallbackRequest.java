package com.paylink.paylink.integration.callback;

public record CallbackRequest(
        String paymentReference,
        String externalEventId,
        String status,
        String billerTransactionReference,
        String errorCode,
        String message,
        String signature) {
}
