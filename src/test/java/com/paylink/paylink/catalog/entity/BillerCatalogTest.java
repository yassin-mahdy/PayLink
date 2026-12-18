package com.paylink.paylink.catalog.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BillerCatalogTest {

    private final BillerCatalog catalog = new BillerCatalog();

    private BillerService biller(String code) {
        return new BillerService(code, new BigDecimal("10.00"), new BigDecimal("5000.00"));
    }

    @Test
    void anAddedBillerCanBeFoundByItsCode() {
        BillerService electricity = biller("ELECTRICITY");

        catalog.add(electricity);

        assertEquals(Optional.of(electricity), catalog.find("ELECTRICITY"));
    }

    @Test
    void anUnknownCodeIsNotFound() {
        assertTrue(catalog.find("WATER").isEmpty());
    }

    @Test
    void addingTheSameCodeTwiceIsRejected() {
        catalog.add(biller("ELECTRICITY"));

        assertThrows(IllegalArgumentException.class, () -> catalog.add(biller("ELECTRICITY")));
    }
}
