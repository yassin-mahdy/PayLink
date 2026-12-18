package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.payments.api.FraudCheckContext;

public abstract class AbstractFraudCheckHandler implements FraudCheckHandler {

    private FraudCheckHandler next;

    @Override
    public final FraudCheckHandler linkWith(FraudCheckHandler handler) {
        next = handler;
        return handler;
    }

    @Override
    public final FraudCheckResult handle(FraudCheckContext request) {
        FraudCheckResult result = evaluate(request);
        if (!result.approved() || next == null) {
            return result;
        }
        return next.handle(request);
    }

    protected abstract FraudCheckResult evaluate(FraudCheckContext request);
}
