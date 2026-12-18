package com.paylink.paylink.payments.api;

public interface PaymentResultHandler {

    void handle(PaymentResult result);

    default void handleStatusRequeryResult(PaymentResult result, int attemptNumber) {
        throw new UnsupportedOperationException(
                "The payment result handler does not support atomic status-requery processing");
    }
}