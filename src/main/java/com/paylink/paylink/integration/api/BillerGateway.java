package com.paylink.paylink.integration.api;

/** The only way Payments talks to billers. */
public interface BillerGateway {

    BillerInquiryResult inquire(BillerInquiryRequest request);

    BillerPaymentResult pay(BillerPaymentRequest request);

    /** Asks about an earlier payment. It never charges again. */
    BillerPaymentResult checkPaymentStatus(BillerStatusRequest request);
}
