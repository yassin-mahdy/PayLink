package com.paylink.paylink.notification;

import java.util.Optional;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationEventConfig {

    @Bean
    TopicExchange paymentEventsExchange() {
        return new TopicExchange(NotificationEvents.EXCHANGE);
    }

    @Bean
    Queue notificationsQueue() {
        return new Queue(NotificationEvents.QUEUE, true);
    }

    @Bean
    Binding notificationsBinding(Queue notificationsQueue, TopicExchange paymentEventsExchange) {
        return BindingBuilder.bind(notificationsQueue).to(paymentEventsExchange).with(NotificationEvents.ROUTING_KEY);
    }

    /** Uses the Accounts directory once it exists. Until then nobody can be reached, so nothing is sent. */
    @Bean
    PaymentEventHandler paymentEventHandler(NotificationSender sender, ObjectProvider<RecipientDirectory> directory) {
        return new PaymentEventHandler(sender, directory.getIfAvailable(() -> customerId -> Optional.empty()));
    }

    @Bean
    PaymentEventListener paymentEventListener(PaymentEventHandler handler) {
        return new PaymentEventListener(new PaymentEventParser(), handler::handle);
    }
}
