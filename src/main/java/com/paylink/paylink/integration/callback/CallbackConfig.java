package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.callback.persistence.JpaCallbackEventStore;
import com.paylink.paylink.integration.callback.persistence.ProcessedCallbackEventRepository;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CallbackConfig {

    /** Sends results to the Payments PaymentResultHandler once that bean exists. */
    @Bean
    PaymentOutcomeSink paymentOutcomeSink(ObjectProvider<PaymentResultHandler> handler) {
        return new PaymentResultHandlerSink(() -> handler.getIfAvailable());
    }

    @Bean
    CallbackEventStore callbackEventStore(ProcessedCallbackEventRepository repository) {
        return new JpaCallbackEventStore(repository);
    }

    @Bean
    CallbackReceiver callbackReceiver(
            @Value("${paylink.callbacks.topupnet.secret:dev-callback-secret}") String secret,
            PaymentOutcomeSink sink,
            CallbackEventStore events) {
        return new CallbackReceiver(secret, sink, events);
    }
}