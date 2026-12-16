package com.paylink.paylink.integration.adapter;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerAdapterFactoryTest {

    private final BillerAdapter electro = new FakeAdapter("ELECTROCO");
    private final BillerAdapter aqua = new FakeAdapter("AQUACO");
    private final BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electro, aqua));

    @Test
    void picksTheAdapterByBillerCode() {
        assertSame(electro, factory.forBiller("ELECTROCO"));
        assertSame(aqua, factory.forBiller("AQUACO"));
    }

    @Test
    void rejectsAnUnknownBiller() {
        assertThrows(IllegalArgumentException.class, () -> factory.forBiller("NOPE"));
    }

    private record FakeAdapter(String billerCode) implements BillerAdapter {

        @Override
        public BillerInquiryResult inquire(BillerInquiryRequest request) {
            return null;
        }

        @Override
        public BillerPaymentResult pay(BillerPaymentRequest request) {
            return null;
        }

        @Override
        public BillerPaymentResult checkPaymentStatus(BillerStatusRequest request) {
            return null;
        }
    }
}
