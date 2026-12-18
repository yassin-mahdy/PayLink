package com.paylink.paylink.fees.strategy;

import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.persistence.FeeRule;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class FixedFeeStrategy implements FeeCalculationStrategy {

    @Override
    public String calculationMethod() {
        return "FIXED";
    }

    @Override
    public BigDecimal calculate(FeeRule rule, BigDecimal billAmount) {
        if (rule.getFixedFee() == null || rule.getFixedFee().signum() < 0
                || rule.getPercentageRate() != null || rule.getMinimumFee() != null
                || rule.getTierThreshold() != null || rule.getFeeAtOrBelow() != null
                || rule.getFeeAbove() != null) {
            throw invalidConfiguration("FIXED rules require only a nonnegative fixed fee");
        }
        return rule.getFixedFee();
    }

    private static FeeCalculationException invalidConfiguration(String message) {
        return new FeeCalculationException(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION, message);
    }
}
