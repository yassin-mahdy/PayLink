package com.paylink.paylink.fraud.api;

import com.paylink.paylink.payments.api.FraudCheckContext;

public interface FraudCheckService {

    FraudCheckResult check(FraudCheckContext request);
}
