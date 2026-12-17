package com.paylink.paylink.integration.adapter;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Chooses the adapter that handles a given biller code. */
public class BillerAdapterFactory {

    private final Map<String, BillerAdapter> adapters;

    public BillerAdapterFactory(List<BillerAdapter> adapters) {
        this.adapters = adapters.stream()
                .collect(Collectors.toUnmodifiableMap(BillerAdapter::billerCode, Function.identity()));
    }

    public BillerAdapter forBiller(String billerCode) {
        BillerAdapter adapter = billerCode == null ? null : adapters.get(billerCode);
        if (adapter == null) {
            throw new IllegalArgumentException("Unknown biller: " + billerCode);
        }
        return adapter;
    }
}
