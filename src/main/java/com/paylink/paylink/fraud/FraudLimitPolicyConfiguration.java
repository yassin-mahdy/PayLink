package com.paylink.paylink.fraud;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FraudLimitPolicyConfiguration {

    @Bean
    @ConditionalOnMissingBean(FraudLimitPolicy.class)
    FraudLimitPolicy unresolvedFraudLimitPolicy() {
        return new UnresolvedFraudLimitPolicy();
    }
}
