package com.paylink.paylink.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.catalog.entity.BillerCatalog;
import com.paylink.paylink.catalog.entity.BillerService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillerCatalogServiceTest {

    private final BillerCatalog store = new BillerCatalog();
    private final BillerCatalogService service = new DefaultBillerCatalogService(store);

    @BeforeEach
    void addElectricity() {
        BillerService electro = new BillerService("ELECTROCO", new BigDecimal("10.00"), new BigDecimal("5000.00"));
        electro.requireField("meterNumber");
        store.add(electro);
    }

    @Test
    void returnsWhatPaymentsNeedsToValidateAPayment() {
        BillerServiceDetails details = service.getServiceDetails("ELECTROCO", BillerService.DEFAULT_SERVICE_CODE);

        assertEquals("ELECTROCO", details.billerCode());
        assertEquals(BillerService.DEFAULT_SERVICE_CODE, details.serviceCode());
        assertTrue(details.active());
        assertEquals(List.of("meterNumber"), details.requiredFields());
        assertEquals(new BigDecimal("10.00"), details.minAmount());
        assertEquals(new BigDecimal("5000.00"), details.maxAmount());
    }

    @Test
    void aDisabledBillerIsReportedAsNotActive() {
        store.disable("ELECTROCO");

        assertFalse(service.getServiceDetails("ELECTROCO", BillerService.DEFAULT_SERVICE_CODE).active());
    }

    @Test
    void anUnknownBillerIsRefused() {
        assertThrows(UnknownBillerServiceException.class,
                () -> service.getServiceDetails("NOPE", BillerService.DEFAULT_SERVICE_CODE));
    }

    @Test
    void anUnknownServiceOfAKnownBillerIsRefused() {
        assertThrows(UnknownBillerServiceException.class,
                () -> service.getServiceDetails("ELECTROCO", "PREPAID"));
    }
}
