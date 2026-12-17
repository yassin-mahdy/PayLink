
package com.paylink.paylink.payments.api;

import com.paylink.paylink.integration.api.BillerOutcome;

public record PaymentResult(
        String paymentReference,
        String externalEventId,
        BillerOutcome outcome,
        String billerTransactionReference,
        String errorCode,
        String message
) {
}
