package com.paylink.paylink.catalog.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RequiredFieldsTest {

    private final BillerService service = new BillerService(
            "ELECTRICITY", new BigDecimal("10.00"), new BigDecimal("5000.00"));

    @BeforeEach
    void requireMeterNumber() {
        service.requireField("meterNumber");
    }

    @Test
    void nothingIsMissingWhenTheFieldIsProvided() {
        assertEquals(List.of(), service.missingFields(Map.of("meterNumber", "12345")));
    }

    @Test
    void reportsAFieldThatWasNotSent() {
        assertEquals(List.of("meterNumber"), service.missingFields(Map.of()));
    }

    @Test
    void reportsABlankFieldAsMissing() {
        assertEquals(List.of("meterNumber"), service.missingFields(Map.of("meterNumber", "  ")));
    }
}
