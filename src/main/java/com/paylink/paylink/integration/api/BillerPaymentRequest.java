package com.paylink.paylink.integration.api;

import java.math.BigDecimal;
import java.util.Map;

public record BillerPaymentRequest(
        String paymentReference,
        String billerCode,
        String serviceCode,
        String customerAccount,
        BigDecimal amount,
        Map<String, String> fields) {
}
