package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.payments.api.FraudCheckContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
public class BlockedAccountFraudCheck extends AbstractFraudCheckHandler {

    @Override
    protected FraudCheckResult evaluate(FraudCheckContext request) {
        if ("BLOCKED".equalsIgnoreCase(request.customerAccountStatus())) {
            return FraudCheckResult.rejected(
                    "ACCOUNT_BLOCKED", "Payments are blocked for this customer account");
        }
        return FraudCheckResult.pass();
    }
}
