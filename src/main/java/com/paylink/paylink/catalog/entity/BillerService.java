package com.paylink.paylink.catalog.entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class BillerService {

    /** Every biller has one service with this code until services are managed separately. */
    public static final String DEFAULT_SERVICE_CODE = "DEFAULT";

    private final String code;
    private volatile BigDecimal minAmount;
    private volatile BigDecimal maxAmount;
    private final List<String> requiredFields = new CopyOnWriteArrayList<>();
    private volatile boolean active = true;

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

    public void requireField(String name) {
        requiredFields.add(name);
    }

    public void update(BigDecimal minAmount, BigDecimal maxAmount, List<String> newRequiredFields) {
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.requiredFields.clear();
        if (newRequiredFields != null) {
            this.requiredFields.addAll(newRequiredFields);
        }
    }

    public List<String> missingFields(Map<String, String> values) {
        return requiredFields.stream()
                .filter(name -> values.getOrDefault(name, "").isBlank())
                .toList();
    }

    public void disable() {
        active = false;
    }

    public boolean isActive() {
        return active;
    }

    public String getCode() {
        return code;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public List<String> getRequiredFields() {
        return List.copyOf(requiredFields);
    }
}
