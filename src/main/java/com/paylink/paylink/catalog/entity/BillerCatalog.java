package com.paylink.paylink.catalog.entity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory list of billers, found by code. Used in tests; the application stores billers in SQL.
 * Every method is synchronized so concurrent requests cannot corrupt the map.
 */
public class BillerCatalog implements BillerStore {

    private final Map<String, BillerService> billers = new LinkedHashMap<>();

    @Override
    public synchronized void add(BillerService biller) {
        if (billers.putIfAbsent(biller.getCode(), biller) != null) {
            throw new IllegalArgumentException("Biller code already exists: " + biller.getCode());
        }
    }

    @Override
    public synchronized void update(BillerService biller) {
        BillerService existing = find(biller.getCode())
                .orElseThrow(() -> new IllegalArgumentException("Unknown biller code: " + biller.getCode()));
        existing.update(biller.getMinAmount(), biller.getMaxAmount(), biller.getRequiredFields());
    }

    @Override
    public synchronized Optional<BillerService> find(String code) {
        return Optional.ofNullable(billers.get(code));
    }

    @Override
    public synchronized void disable(String code) {
        find(code)
                .orElseThrow(() -> new IllegalArgumentException("Unknown biller code: " + code))
                .disable();
    }

    @Override
    public synchronized List<BillerService> activeBillers() {
        return billers.values().stream().filter(BillerService::isActive).toList();
    }
}
