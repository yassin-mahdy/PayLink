package com.paylink.paylink.wallet;

public class WalletOperationException extends RuntimeException {

    public enum Reason {
        INVALID_WALLET_ID,
        INVALID_AGENT_ACCOUNT,
        INVALID_AMOUNT,
        INVALID_REFERENCE,
        WALLET_NOT_FOUND,
        PAYMENT_NOT_FOUND,
        PAYMENT_NOT_COMPLETED,
        HOLD_NOT_FOUND,
        INSUFFICIENT_FUNDS,
        INVALID_HOLD_STATE,
        IDEMPOTENCY_CONFLICT
    }

    private final Reason reason;

    public WalletOperationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public WalletOperationException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
