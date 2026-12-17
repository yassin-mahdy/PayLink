package com.paylink.paylink.notification;

import java.math.BigDecimal;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads the JSON of a payment event. Fields Notifications does not know are ignored. */
public class PaymentEventParser {

    private final JsonMapper mapper = JsonMapper.builder().build();

    public PaymentEvent parse(String json) {
        JsonNode node;
        try {
            node = mapper.readTree(json);
        } catch (RuntimeException e) {
            throw new InvalidPaymentEventException("The event is not valid JSON", e);
        }
        String eventId = requiredText(node, "eventId");
        String eventType = requiredText(node, "eventType");
        String paymentReference = requiredText(node, "paymentReference");
        if (!node.path("customerId").isNumber()) {
            throw new InvalidPaymentEventException("The event has no customerId");
        }
        BigDecimal amount = node.path("amount").isNumber() ? node.path("amount").decimalValue() : null;
        if (PaymentEvent.COMPLETED.equals(eventType) && amount == null) {
            throw new InvalidPaymentEventException("A PaymentCompleted event needs an amount");
        }
        return new PaymentEvent(eventId, eventType, paymentReference,
                node.path("customerId").longValue(), node.path("billerCode").textValue(),
                amount, node.path("reason").textValue());
    }

    private static String requiredText(JsonNode node, String field) {
        String value = node.path(field).textValue();
        if (value == null || value.isBlank()) {
            throw new InvalidPaymentEventException("The event has no " + field);
        }
        return value;
    }
}
