package com.paylink.paylink.catalog.service;

import java.math.BigDecimal;
import java.util.List;

/** What Payments needs to know about a biller service before it accepts a payment. */
public record BillerServiceDetails(
        String billerCode,
        String serviceCode,
        boolean active,
        List<String> requiredFields,
        BigDecimal minAmount,
        BigDecimal maxAmount) {
}
