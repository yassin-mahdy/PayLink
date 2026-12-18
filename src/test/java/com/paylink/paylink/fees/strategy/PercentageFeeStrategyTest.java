package com.paylink.paylink.fees.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.persistence.FeeRule;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PercentageFeeStrategyTest {

    private final PercentageFeeStrategy strategy = new PercentageFeeStrategy();

    @Test
    void calculatesPercentageWhenMinimumFeeIsNull() {
        FeeRule rule = validRule();
        when(rule.getMinimumFee()).thenReturn(null);

        assertThat(strategy.calculate(rule, new BigDecimal("200.00")))
                .isEqualByComparingTo("3.00");
    }

    @ParameterizedTest
    @EnumSource(InvalidConfiguration.class)
    void rejectsInvalidConfigurations(InvalidConfiguration invalidConfiguration) {
        FeeRule rule = validRule();
        switch (invalidConfiguration) {
            case NULL_RATE -> when(rule.getPercentageRate()).thenReturn(null);
            case NEGATIVE_RATE -> when(rule.getPercentageRate()).thenReturn(new BigDecimal("-0.0001"));
            case NEGATIVE_MINIMUM_FEE -> when(rule.getMinimumFee()).thenReturn(new BigDecimal("-0.01"));
            case UNEXPECTED_FIXED_FEE -> when(rule.getFixedFee()).thenReturn(new BigDecimal("1.00"));
            case UNEXPECTED_TIER_THRESHOLD -> when(rule.getTierThreshold()).thenReturn(new BigDecimal("1.00"));
            case UNEXPECTED_FEE_AT_OR_BELOW -> when(rule.getFeeAtOrBelow()).thenReturn(new BigDecimal("1.00"));
            case UNEXPECTED_FEE_ABOVE -> when(rule.getFeeAbove()).thenReturn(new BigDecimal("1.00"));
        }

        assertThatThrownBy(() -> strategy.calculate(rule, new BigDecimal("200.00")))
                .isInstanceOfSatisfying(FeeCalculationException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION));
    }

    private static FeeRule validRule() {
        FeeRule rule = mock(FeeRule.class);
        when(rule.getPercentageRate()).thenReturn(new BigDecimal("1.5000"));
        when(rule.getMinimumFee()).thenReturn(new BigDecimal("1.00"));
        when(rule.getFixedFee()).thenReturn(null);
        when(rule.getTierThreshold()).thenReturn(null);
        when(rule.getFeeAtOrBelow()).thenReturn(null);
        when(rule.getFeeAbove()).thenReturn(null);
        return rule;
    }

    private enum InvalidConfiguration {
        NULL_RATE,
        NEGATIVE_RATE,
        NEGATIVE_MINIMUM_FEE,
        UNEXPECTED_FIXED_FEE,
        UNEXPECTED_TIER_THRESHOLD,
        UNEXPECTED_FEE_AT_OR_BELOW,
        UNEXPECTED_FEE_ABOVE
    }
}
