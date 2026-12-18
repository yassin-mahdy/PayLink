package com.paylink.paylink.payments.api;

/** Payment admission port with a context-aware bridge for the Fraud module. */
@FunctionalInterface
public interface PaymentRiskCheck {

    void validate(CreatePaymentRequest request);

    default PaymentRiskDecision checkFraud(
            FraudCheckContext fraudRequest, CreatePaymentRequest paymentRequest) {
        validate(paymentRequest);
        return PaymentRiskDecision.pass();
    }
}
