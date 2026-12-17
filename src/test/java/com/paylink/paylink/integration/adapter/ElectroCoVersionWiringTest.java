package com.paylink.paylink.integration.adapter;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Change request: ElectroCo moves to API v2. The factory must hand out the v2 adapter for the
 * ELECTROCO code, and only the Biller Integration configuration decides that.
 */
@SpringBootTest
class ElectroCoVersionWiringTest {

    @Autowired
    private BillerAdapterFactory factory;

    @Test
    void theFactoryReturnsTheVersionTwoAdapterForElectroCo() {
        assertTrue(factory.forBiller("ELECTROCO") instanceof ElectroCoV2Adapter);
    }
}
