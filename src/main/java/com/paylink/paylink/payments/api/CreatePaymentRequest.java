package com.paylink.paylink.payments.api;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record CreatePaymentRequest(
        Long customerAccountId,
        Long agentAccountId,
        String billerCode,
        String serviceCode,
        String customerServiceReference,
        BigDecimal amount,
        Map<String, String> fields) {

    public CreatePaymentRequest {
        fields = fields == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }
}
