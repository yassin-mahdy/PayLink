package com.paylink.paylink.catalog.entity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory list of billers, found by code. Database storage comes later.
 * Every method is synchronized so concurrent requests cannot corrupt the map.
 */
public class BillerCatalog {

    private final Map<String, BillerService> billers = new LinkedHashMap<>();

    public synchronized void add(BillerService biller) {
        if (billers.putIfAbsent(biller.getCode(), biller) != null) {
            throw new IllegalArgumentException("Biller code already exists: " + biller.getCode());
        }
    }

    public synchronized Optional<BillerService> find(String code) {
        return Optional.ofNullable(billers.get(code));
    }

    public synchronized void disable(String code) {
        find(code)
                .orElseThrow(() -> new IllegalArgumentException("Unknown biller code: " + code))
                .disable();
    }

    public synchronized List<BillerService> activeBillers() {
        return billers.values().stream().filter(BillerService::isActive).toList();
    }
}