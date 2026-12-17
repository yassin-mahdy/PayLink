package com.paylink.paylink.integration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class BillerAdapterWiringTest {

    @Autowired
    private BillerAdapterFactory factory;

    @Test
    void factoryFindsElectroCo() {
        assertEquals(ElectroCoV2Adapter.class, factory.forBiller(ElectroCoV2Adapter.BILLER_CODE).getClass());
    }

    @Test
    void factoryFindsTopUpNet() {
        assertEquals(TopUpNetAdapter.class, factory.forBiller(TopUpNetAdapter.BILLER_CODE).getClass());
    }

    @Test
    void factoryFindsAquaCo() {
        assertEquals(AquaCoAdapter.class, factory.forBiller(AquaCoAdapter.BILLER_CODE).getClass());
    }
}
