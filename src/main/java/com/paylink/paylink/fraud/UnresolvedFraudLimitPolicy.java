package com.paylink.paylink.fraud;

import java.util.Optional;

public class UnresolvedFraudLimitPolicy implements FraudLimitPolicy {

    @Override
    public Optional<AmountBasis> singlePaymentAmountBasis() {
        return Optional.empty();
    }

    @Override
    public Optional<AmountBasis> dailyLimitAmountBasis() {
        return Optional.empty();
    }

    @Override
    public Optional<DailyLimitPolicy> dailyLimitPolicy() {
        return Optional.empty();
    }

    @Override
    public Optional<VelocityWindowPolicy> velocityWindowPolicy() {
        return Optional.empty();
    }
}
