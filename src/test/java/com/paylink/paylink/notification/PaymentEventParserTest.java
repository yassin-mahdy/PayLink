package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PaymentEventParserTest {

    private final PaymentEventParser parser = new PaymentEventParser();

    @Test
    void readsACompletedEvent() {
        PaymentEvent event = parser.parse("""
                {"eventId":"EVT-1","eventType":"PaymentCompleted","occurredAt":"2026-12-13T12:00:00Z",
                 "paymentReference":"PAY-1","customerId":1001,"billerCode":"ELECTROCO","amount":350.00,
                 "somethingNew":"ignored"}""");

        assertEquals("EVT-1", event.eventId());
        assertEquals("PaymentCompleted", event.eventType());
        assertEquals("PAY-1", event.paymentReference());
        assertEquals(1001L, event.customerId());
        assertEquals(new BigDecimal("350.00"), event.amount());
    }

    @Test
    void readsAFailedEventWithItsReason() {
        PaymentEvent event = parser.parse("""
                {"eventId":"EVT-2","eventType":"PaymentFailed","paymentReference":"PAY-2",
                 "customerId":1001,"reason":"Biller refused the payment"}""");

        assertEquals("Biller refused the payment", event.reason());
    }

    @Test
    void refusesBrokenJson() {
        assertThrows(InvalidPaymentEventException.class, () -> parser.parse("{not json"));
    }

    @Test
    void refusesAnEventWithoutAnId() {
        assertThrows(InvalidPaymentEventException.class, () -> parser.parse("""
                {"eventType":"PaymentFailed","paymentReference":"PAY-2","customerId":1001}"""));
    }

    @Test
    void refusesACompletedEventWithoutAnAmount() {
        assertThrows(InvalidPaymentEventException.class, () -> parser.parse("""
                {"eventId":"EVT-3","eventType":"PaymentCompleted","paymentReference":"PAY-3","customerId":1001}"""));
    }
}
