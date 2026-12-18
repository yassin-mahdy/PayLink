package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.api.FraudCheckService;
import com.paylink.paylink.fraud.api.FraudPolicyUnresolvedException;
import com.paylink.paylink.fraud.persistence.FraudActivityStore;
import com.paylink.paylink.payments.api.CreatePaymentRequest;
import com.paylink.paylink.payments.api.FraudCheckContext;
import com.paylink.paylink.payments.api.PaymentRiskCheck;
import com.paylink.paylink.payments.api.PaymentRiskDecision;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudCheckServiceImpl implements FraudCheckService, PaymentRiskCheck {

    private final FraudCheckChain chain;
    private final FraudActivityStore activityStore;

    public FraudCheckServiceImpl(FraudCheckChain chain, FraudActivityStore activityStore) {
        this.chain = chain;
        this.activityStore = activityStore;
    }

    @Override
    @Transactional
    public FraudCheckResult check(FraudCheckContext request) {
        activityStore.lockCustomer(request.customerAccountId());
        return chain.check(request);
    }

    @Override
    public void validate(CreatePaymentRequest request) {
        throw new UnsupportedOperationException(
                "Fraud checks require the customer account and persisted payment context");
    }

    @Override
    @Transactional
    public PaymentRiskDecision checkFraud(
            FraudCheckContext fraudRequest, CreatePaymentRequest paymentRequest) {
        try {
            FraudCheckResult result = check(fraudRequest);
            return result.approved()
                    ? PaymentRiskDecision.pass()
                    : PaymentRiskDecision.rejected(result.reasonCode(), result.reason());
        } catch (FraudPolicyUnresolvedException exception) {
            return PaymentRiskDecision.policyUnavailable(exception.getMessage());
        }
    }
}
