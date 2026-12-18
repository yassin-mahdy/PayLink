package com.paylink.paylink.catalog.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BillerServiceTest {

    private final BillerService service = new BillerService(
            "ELECTRICITY", new BigDecimal("10.00"), new BigDecimal("5000.00"));

    @Test
    void acceptsAmountsOnAndInsideTheLimits() {
        assertTrue(service.accepts(new BigDecimal("10.00")));
        assertTrue(service.accepts(new BigDecimal("350.00")));
        assertTrue(service.accepts(new BigDecimal("5000.00")));
    }

    @Test
    void rejectsAmountsOutsideTheLimits() {
        assertFalse(service.accepts(new BigDecimal("9.99")));
        assertFalse(service.accepts(new BigDecimal("5000.01")));
    }

    @Test
    void disabledServiceRejectsEveryAmount() {
        service.disable();

        assertFalse(service.accepts(new BigDecimal("350.00")));
    }
}
