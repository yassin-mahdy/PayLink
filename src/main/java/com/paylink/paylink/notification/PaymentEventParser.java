package com.paylink.paylink.notification;

import java.math.BigDecimal;
import java.util.Map;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Reads the JSON of a payment event. Fields Notifications does not know are ignored. */
public class PaymentEventParser {

    // Decimals are read as BigDecimal so 350.00 stays 350.00.
    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    @SuppressWarnings("unchecked")
    public PaymentEvent parse(String json) {
        Map<String, Object> fields;
        try {
            fields = mapper.readValue(json, Map.class);
        } catch (RuntimeException e) {
            throw new InvalidPaymentEventException("The event is not a valid JSON object", e);
        }
        return fromFields(fields);
    }

    static PaymentEvent fromFields(Map<String, Object> fields) {
        if (fields == null) {
            throw new InvalidPaymentEventException("The event is empty");
        }
        String eventId = requiredText(fields, "eventId");
        String eventType = requiredText(fields, "eventType");
        String paymentReference = requiredText(fields, "paymentReference");
        if (!(fields.get("customerId") instanceof Number customerId)) {
            throw new InvalidPaymentEventException("The event has no customerId");
        }
        BigDecimal amount = toDecimal(fields.get("amount"));
        if (PaymentEvent.COMPLETED.equals(eventType) && amount == null) {
            throw new InvalidPaymentEventException("A PaymentCompleted event needs an amount");
        }
        return new PaymentEvent(eventId, eventType, paymentReference, customerId.longValue(),
                optionalText(fields, "billerCode"), amount, optionalText(fields, "reason"));
    }

    private static String requiredText(Map<String, Object> fields, String name) {
        String value = optionalText(fields, name);
        if (value == null || value.isBlank()) {
            throw new InvalidPaymentEventException("The event has no " + name);
        }
        return value;
    }

    private static String optionalText(Map<String, Object> fields, String name) {
        return fields.get(name) instanceof String text ? text : null;
    }

    private static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return value instanceof Number number ? new BigDecimal(number.toString()) : null;
    }
}
