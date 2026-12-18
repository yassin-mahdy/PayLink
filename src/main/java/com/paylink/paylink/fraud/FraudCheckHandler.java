package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.payments.api.FraudCheckContext;

public interface FraudCheckHandler {

    FraudCheckHandler linkWith(FraudCheckHandler handler);

    FraudCheckResult handle(FraudCheckContext request);
}
