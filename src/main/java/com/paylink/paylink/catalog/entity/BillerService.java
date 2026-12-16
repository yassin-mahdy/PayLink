package com.paylink.paylink.catalog.entity;

import java.math.BigDecimal;

public class BillerService {

    private final String code;
    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private boolean active = true;

    public BillerService(String code, BigDecimal minAmount, BigDecimal maxAmount) {
        this.code = code;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
    }

    public boolean accepts(BigDecimal amount) {
        return active
                && amount.compareTo(minAmount) >= 0
                && amount.compareTo(maxAmount) <= 0;
    }

    public void disable() {
        active = false;
    }

    public String getCode() {
        return code;
    }
}
