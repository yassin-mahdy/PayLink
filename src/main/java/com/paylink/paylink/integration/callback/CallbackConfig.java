package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.callback.persistence.JdbcCallbackEventStore;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class CallbackConfig {

    /** Sends results to the Payments PaymentResultHandler once that bean exists. */
    @Bean
    PaymentOutcomeSink paymentOutcomeSink(ObjectProvider<PaymentResultHandler> handler) {
        return new PaymentResultHandlerSink(() -> handler.getIfAvailable());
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
