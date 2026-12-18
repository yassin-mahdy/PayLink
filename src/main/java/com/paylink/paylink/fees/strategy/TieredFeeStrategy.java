package com.paylink.paylink.fees.strategy;

import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.persistence.FeeRule;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class TieredFeeStrategy implements FeeCalculationStrategy {

    @Override
    public String calculationMethod() {
        return "TIERED";
    }

    @Override
    public BigDecimal calculate(FeeRule rule, BigDecimal billAmount) {
        BigDecimal threshold = rule.getTierThreshold();
        BigDecimal feeAtOrBelow = rule.getFeeAtOrBelow();
        BigDecimal feeAbove = rule.getFeeAbove();
        if (threshold == null || threshold.signum() < 0
                || feeAtOrBelow == null || feeAtOrBelow.signum() < 0
                || feeAbove == null || feeAbove.signum() < 0
                || rule.getFixedFee() != null || rule.getPercentageRate() != null
                || rule.getMinimumFee() != null) {
            throw invalidConfiguration(
                    "TIERED rules require a nonnegative threshold and fee for each tier only");
        }
        return billAmount.compareTo(threshold) <= 0 ? feeAtOrBelow : feeAbove;
    }

    private static FeeCalculationException invalidConfiguration(String message) {
        return new FeeCalculationException(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION, message);
    }
}
