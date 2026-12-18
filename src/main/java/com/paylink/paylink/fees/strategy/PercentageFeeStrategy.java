package com.paylink.paylink.fees.strategy;

import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.persistence.FeeRule;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

@Component
public class PercentageFeeStrategy implements FeeCalculationStrategy {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    @Override
    public String calculationMethod() {
        return "PERCENTAGE";
    }

    @Override
    public BigDecimal calculate(FeeRule rule, BigDecimal billAmount) {
        BigDecimal rate = rule.getPercentageRate();
        BigDecimal minimumFee = rule.getMinimumFee();
        if (rate == null || rate.signum() < 0 || (minimumFee != null && minimumFee.signum() < 0)
                || rule.getFixedFee() != null || rule.getTierThreshold() != null
                || rule.getFeeAtOrBelow() != null || rule.getFeeAbove() != null) {
            throw invalidConfiguration("PERCENTAGE rules require a nonnegative rate and optional minimum fee");
        }

        // Monetary percentage results use deterministic two-decimal HALF_UP rounding.
        BigDecimal calculated = billAmount.multiply(rate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        return minimumFee == null ? calculated : calculated.max(minimumFee);
    }

    private static FeeCalculationException invalidConfiguration(String message) {
        return new FeeCalculationException(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION, message);
    }
}
