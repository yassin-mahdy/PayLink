package com.paylink.paylink.integration.reconciliation;

/** The payment states Reconciliation needs to read. Payments owns them. */
public enum PaymentStatus {
    COMPLETED,
    UNKNOWN,
    FAILED,
    REFUNDED,
    OTHER
}
