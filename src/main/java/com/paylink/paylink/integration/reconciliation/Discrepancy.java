package com.paylink.paylink.integration.reconciliation;

public record Discrepancy(String paymentReference, Reason reason, String message) {

    public enum Reason {
        SUCCESS_FOR_FAILED_PAYMENT,
        SUCCESS_FOR_REFUNDED_PAYMENT,
        NO_MATCHING_PAYMENT,
        COMPLETED_BUT_NOT_SETTLED
    }
}
