package com.paylink.paylink.catalog.entity;

import java.util.List;
import java.util.Optional;

/** Where billers are kept. The controller only knows this interface, not how billers are stored. */
public interface BillerStore {

    void add(BillerService biller);

    void update(BillerService biller);

    Optional<BillerService> find(String code);

    void disable(String code);

    List<BillerService> activeBillers();
}
