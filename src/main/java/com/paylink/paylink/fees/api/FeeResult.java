package com.paylink.paylink.fees.api;

import java.math.BigDecimal;

public record FeeResult(
        BigDecimal serviceFee,
        BigDecimal agentCommission,
        BigDecimal finalCustomerAmount) {
}
