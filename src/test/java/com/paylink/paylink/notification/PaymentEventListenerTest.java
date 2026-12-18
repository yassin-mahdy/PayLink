package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

class PaymentEventListenerTest {

    private final List<PaymentEvent> handled = new ArrayList<>();
    private final PaymentEventListener listener = new PaymentEventListener(new PaymentEventParser(), handled::add);

    private static Message message(String body) {
        return new Message(body.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void aGoodMessageIsHandedToTheHandler() {
        listener.onMessage(message("""
                {"eventId":"EVT-1","eventType":"PaymentFailed","paymentReference":"PAY-1","customerId":7}"""));

        assertEquals(1, handled.size());
    }

    @Test
    void aBrokenMessageIsRejectedWithoutBeingQueuedAgain() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message("{nope")));
    }
}
