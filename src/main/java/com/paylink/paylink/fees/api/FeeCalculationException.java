package com.paylink.paylink.fees.api;

public class FeeCalculationException extends RuntimeException {

    public enum Reason {
        INVALID_BILLER_CODE,
        INVALID_SERVICE_CODE,
        BILLER_NOT_FOUND,
        SERVICE_NOT_FOUND,
        INVALID_BILL_AMOUNT,
        FINAL_AMOUNT_OVERFLOW,
        INVALID_AGENT_ID,
        FEE_RULE_NOT_FOUND,
        AMBIGUOUS_FEE_RULE,
        INVALID_FEE_CONFIGURATION
    }

    private final Reason reason;

    public FeeCalculationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
