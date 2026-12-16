package com.paylink.paylink.catalog.entity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** In-memory list of billers, found by code. Database storage comes later. */
public class BillerCatalog {

    private final Map<String, BillerService> billers = new LinkedHashMap<>();

    public void add(BillerService biller) {
        if (billers.putIfAbsent(biller.getCode(), biller) != null) {
            throw new IllegalArgumentException("Biller code already exists: " + biller.getCode());
        }
    }

    public Optional<BillerService> find(String code) {
        return Optional.ofNullable(billers.get(code));
    }
}
