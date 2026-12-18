package com.paylink.paylink.payments.api;

import java.math.BigDecimal;
import java.time.Instant;

public record FraudCheckContext(
        long customerAccountId,
        String customerAccountStatus,
        String verificationLevel,
        String paymentReference,
        BigDecimal billAmount,
        BigDecimal totalAmount,
        Instant checkedAt) {
}
