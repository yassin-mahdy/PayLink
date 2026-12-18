package com.paylink.paylink.payments.api;

public class PaymentException extends RuntimeException {

    public enum Reason {
        INVALID_REQUEST,
        UNKNOWN_BILLER,
        INACTIVE_BILLER,
        ACCOUNT_NOT_FOUND,
        INVALID_ACCOUNT,
        WALLET_NOT_FOUND,
        IDEMPOTENCY_CONFLICT,
        BILLER_ADAPTER_NOT_FOUND,
        FRAUD_POLICY_UNCONFIGURED
    }

    private final Reason reason;

    public PaymentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
