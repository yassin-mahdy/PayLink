package com.paylink.paylink.integration.api;

import java.math.BigDecimal;
import java.util.Map;

public record BillerPaymentRequest(
        String paymentReference,
        String billerCode,
        String serviceCode,
        String customerAccount,
        // The bill amount sent to the biller. It never includes PayLink fees.
        BigDecimal amount,
        Map<String, String> fields) {
}
