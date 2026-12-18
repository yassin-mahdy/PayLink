package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.callback.persistence.JdbcCallbackEventStore;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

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

    /** A reservation that was never finished can be taken again after this many minutes. */
    @Bean
    CallbackEventStore callbackEventStore(
            JdbcTemplate jdbc,
            @Value("${paylink.callbacks.reservation-minutes:5}") long reservationMinutes) {
        return new JdbcCallbackEventStore(jdbc, Clock.systemUTC(), Duration.ofMinutes(reservationMinutes));
    }

    @Bean
    CallbackReceiver callbackReceiver(
            @Value("${paylink.callbacks.topupnet.secret:dev-callback-secret}") String secret,
            PaymentOutcomeSink sink,
            CallbackEventStore events) {
        return new CallbackReceiver("TOPUPNET", secret, sink, events);
    }
}