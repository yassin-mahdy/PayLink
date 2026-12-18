package com.paylink.paylink.fees.strategy;

import com.paylink.paylink.fees.persistence.FeeRule;
import java.math.BigDecimal;

public interface FeeCalculationStrategy {

    String calculationMethod();

    BigDecimal calculate(FeeRule rule, BigDecimal billAmount);
}
