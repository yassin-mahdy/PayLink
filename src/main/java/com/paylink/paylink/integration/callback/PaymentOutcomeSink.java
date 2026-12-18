package com.paylink.paylink.integration.callback;

/**
 * Where Integration hands over a result. Payments decides what to do with it.
 * When Payments publishes PaymentResultHandler, a one-line adapter connects the two.
 */
public interface PaymentOutcomeSink {

    void accept(PaymentOutcome outcome);
}
