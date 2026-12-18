package com.paylink.paylink.integration.callback;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CallbackConfig {

    private static final Logger LOG = LoggerFactory.getLogger(CallbackConfig.class);

    /** Temporary: logs the result until Payments publishes PaymentResultHandler. */
    @Bean
    PaymentOutcomeSink paymentOutcomeSink() {
        return outcome -> LOG.info("Payment outcome from {}: {} {}",
                outcome.source(), outcome.paymentReference(), outcome.outcome());
    }

    @Bean
    CallbackReceiver callbackReceiver(
            @Value("${paylink.callbacks.topupnet.secret:dev-callback-secret}") String secret,
            PaymentOutcomeSink sink) {
        return new CallbackReceiver(secret, sink);
    }
}
