package com.paylink.paylink.fees;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class FeesConfiguration {

    @Bean
    Clock feeClock() {
        return Clock.systemUTC();
    }
}
