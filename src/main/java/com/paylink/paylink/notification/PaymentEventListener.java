package com.paylink.paylink.notification;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

/** Reads payment events from the notifications queue. A broken message is dropped, not retried. */
public class PaymentEventListener {

    private final PaymentEventParser parser;
    private final Consumer<PaymentEvent> handler;

    public PaymentEventListener(PaymentEventParser parser, Consumer<PaymentEvent> handler) {
        this.parser = parser;
        this.handler = handler;
    }

    @RabbitListener(queues = NotificationEvents.QUEUE)
    public void onMessage(Message message) {
        PaymentEvent event;
        try {
            event = parser.parse(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (InvalidPaymentEventException e) {
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
        handler.accept(event);
    }
}
