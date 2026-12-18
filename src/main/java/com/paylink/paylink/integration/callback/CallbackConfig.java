package com.paylink.paylink.integration.callback;

import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CallbackConfig {

    private static final Logger LOG = LoggerFactory.getLogger(CallbackConfig.class);

    @Bean
    PaymentOutcomeSink paymentOutcomeSink(PaymentResultHandler paymentResultHandler) {
        return outcome -> {
            LOG.info("Payment outcome from {}: {} {}",
                    outcome.source(), outcome.paymentReference(), outcome.outcome());
            paymentResultHandler.handle(new PaymentResult(
                    outcome.paymentReference(),
                    outcome.externalEventId(),
                    outcome.outcome(),
                    outcome.billerTransactionReference(),
                    outcome.errorCode(),
                    outcome.message()));
        };
    }

    @Bean
    CallbackReceiver callbackReceiver(
            @Value("${paylink.callbacks.topupnet.secret:dev-callback-secret}") String secret,
            PaymentOutcomeSink sink) {
        return new CallbackReceiver(secret, sink);
    }
}
