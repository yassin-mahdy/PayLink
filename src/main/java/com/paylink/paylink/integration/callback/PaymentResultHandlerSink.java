package com.paylink.paylink.integration.callback;

import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import java.util.function.Supplier;

/**
 * Hands a biller result to Payments through its public PaymentResultHandler contract.
 * Integration never changes a payment itself. If Payments has no handler yet, this fails instead of
 * dropping the result, so the callback is not marked as seen and the biller can send it again.
 */
public class PaymentResultHandlerSink implements PaymentOutcomeSink {

    private final Supplier<PaymentResultHandler> handler;

    public PaymentResultHandlerSink(Supplier<PaymentResultHandler> handler) {
        this.handler = handler;
    }

    @Override
    public void accept(PaymentOutcome outcome) {
        PaymentResultHandler target = handler.get();
        if (target == null) {
            throw new IllegalStateException("Payments has no PaymentResultHandler yet");
        }
        target.handle(new PaymentResult(
                outcome.paymentReference(),
                outcome.externalEventId(),
                outcome.outcome(),
                outcome.billerTransactionReference(),
                outcome.errorCode(),
                outcome.message()));
    }
}