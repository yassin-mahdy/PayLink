package com.paylink.paylink.payments.api;

import java.math.BigDecimal;

public record PaymentResponse(
        String paymentReference,
        String status,
        String billerCode,
        String serviceCode,
        BigDecimal billAmount,
        BigDecimal feeAmount,
        BigDecimal totalAmount,
        String failureReason,
        boolean idempotentReplay) {
}
