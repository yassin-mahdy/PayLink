package com.paylink.paylink.integration.api;

import java.math.BigDecimal;

/** amountDue is null unless the outcome is SUCCESS. */
public record BillerInquiryResult(
        BillerOutcome outcome,
        BigDecimal amountDue,
        String errorCode,
        String message) {
}
