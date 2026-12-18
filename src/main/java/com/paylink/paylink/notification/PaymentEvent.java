package com.paylink.paylink.notification;

import java.math.BigDecimal;

/**
 * A payment event as Notifications needs it. amount is set for PaymentCompleted and reason for
 * PaymentFailed. Other fields of the shared event (such as occurredAt) are not needed here.
 */
public record PaymentEvent(
        String eventId,
        String eventType,
        String paymentReference,
        Long customerId,
        String billerCode,
        BigDecimal amount,
        String reason) {

    public static final String COMPLETED = "PaymentCompleted";
    public static final String FAILED = "PaymentFailed";
    public static final String UNKNOWN = "PaymentUnknown";
}
