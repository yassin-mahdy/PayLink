package com.paylink.paylink.catalog.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerCatalogStatusTest {

    private final BillerCatalog catalog = new BillerCatalog();
    private final BillerService electricity = biller("ELECTRICITY");
    private final BillerService water = biller("WATER");

    private BillerService biller(String code) {
        return new BillerService(code, new BigDecimal("10.00"), new BigDecimal("5000.00"));
    }

    @Test
    void activeBillersListsThemInTheOrderTheyWereAdded() {
        catalog.add(electricity);
        catalog.add(water);

        assertEquals(List.of(electricity, water), catalog.activeBillers());
    }

    @Test
    void aDisabledBillerLeavesTheActiveList() {
        catalog.add(electricity);
        catalog.add(water);

        catalog.disable("ELECTRICITY");

        assertEquals(List.of(water), catalog.activeBillers());
        assertFalse(electricity.isActive());
    }

    @Test
    void disablingAnUnknownCodeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> catalog.disable("GAS"));
    }
}
