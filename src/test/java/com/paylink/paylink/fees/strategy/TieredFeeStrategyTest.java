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

class TieredFeeStrategyTest {

    private final TieredFeeStrategy strategy = new TieredFeeStrategy();

    @Test
    void appliesTheFeeForTheMatchingTier() {
        FeeRule rule = validRule();

        assertThat(strategy.calculate(rule, new BigDecimal("200.00")))
                .isEqualByComparingTo("2.00");
        assertThat(strategy.calculate(rule, new BigDecimal("200.01")))
                .isEqualByComparingTo("4.00");
    }

    @ParameterizedTest
    @EnumSource(InvalidConfiguration.class)
    void rejectsInvalidConfigurations(InvalidConfiguration invalidConfiguration) {
        FeeRule rule = validRule();
        switch (invalidConfiguration) {
            case NULL_THRESHOLD -> when(rule.getTierThreshold()).thenReturn(null);
            case NEGATIVE_THRESHOLD -> when(rule.getTierThreshold()).thenReturn(new BigDecimal("-0.01"));
            case NULL_FEE_AT_OR_BELOW -> when(rule.getFeeAtOrBelow()).thenReturn(null);
            case NEGATIVE_FEE_AT_OR_BELOW -> when(rule.getFeeAtOrBelow()).thenReturn(new BigDecimal("-0.01"));
            case NULL_FEE_ABOVE -> when(rule.getFeeAbove()).thenReturn(null);
            case NEGATIVE_FEE_ABOVE -> when(rule.getFeeAbove()).thenReturn(new BigDecimal("-0.01"));
            case UNEXPECTED_FIXED_FEE -> when(rule.getFixedFee()).thenReturn(new BigDecimal("1.00"));
            case UNEXPECTED_PERCENTAGE_RATE -> when(rule.getPercentageRate()).thenReturn(new BigDecimal("1.0000"));
            case UNEXPECTED_MINIMUM_FEE -> when(rule.getMinimumFee()).thenReturn(new BigDecimal("1.00"));
        }

        assertThatThrownBy(() -> strategy.calculate(rule, new BigDecimal("200.00")))
                .isInstanceOfSatisfying(FeeCalculationException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION));
    }

    private static FeeRule validRule() {
        FeeRule rule = mock(FeeRule.class);
        when(rule.getTierThreshold()).thenReturn(new BigDecimal("200.00"));
        when(rule.getFeeAtOrBelow()).thenReturn(new BigDecimal("2.00"));
        when(rule.getFeeAbove()).thenReturn(new BigDecimal("4.00"));
        when(rule.getFixedFee()).thenReturn(null);
        when(rule.getPercentageRate()).thenReturn(null);
        when(rule.getMinimumFee()).thenReturn(null);
        return rule;
    }

    private enum InvalidConfiguration {
        NULL_THRESHOLD,
        NEGATIVE_THRESHOLD,
        NULL_FEE_AT_OR_BELOW,
        NEGATIVE_FEE_AT_OR_BELOW,
        NULL_FEE_ABOVE,
        NEGATIVE_FEE_ABOVE,
        UNEXPECTED_FIXED_FEE,
        UNEXPECTED_PERCENTAGE_RATE,
        UNEXPECTED_MINIMUM_FEE
    }
}
