package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.api.FraudPolicyUnresolvedException;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.math.BigDecimal;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(30)
public class SinglePaymentLimitFraudCheck extends AbstractFraudCheckHandler {

    private static final BigDecimal MINIMUM_AMOUNT = new BigDecimal("5.00");
    private static final BigDecimal MAXIMUM_AMOUNT = new BigDecimal("10000.00");

    private final FraudLimitPolicy policy;

    public SinglePaymentLimitFraudCheck(FraudLimitPolicy policy) {
        this.policy = policy;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckContext request) {
        FraudLimitPolicy.AmountBasis basis = policy.singlePaymentAmountBasis()
                .orElseThrow(() -> new FraudPolicyUnresolvedException(
                        "AMB-10: the amount basis for single-payment limits is unresolved"));
        BigDecimal amount = switch (basis) {
            case BILL_AMOUNT -> request.billAmount();
            case TOTAL_AMOUNT -> request.totalAmount();
        };
        if (amount.compareTo(MINIMUM_AMOUNT) < 0 || amount.compareTo(MAXIMUM_AMOUNT) > 0) {
            return FraudCheckResult.rejected(
                    "SINGLE_PAYMENT_LIMIT",
                    "Payment amount must be between 5.00 and 10000.00 EGP");
        }
        return FraudCheckResult.pass();
    }
}
