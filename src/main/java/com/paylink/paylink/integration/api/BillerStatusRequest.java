package com.paylink.paylink.integration.api;

/** billerTransactionReference is null if the biller never returned one. */
public record BillerStatusRequest(
        String paymentReference,
        String billerCode,
        String billerTransactionReference) {
}
