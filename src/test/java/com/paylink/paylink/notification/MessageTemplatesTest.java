package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MessageTemplatesTest {

    @Test
    void completedMessageHasTheReferenceAndTheAmount() {
        String text = MessageTemplates.completed("PAY-1", new BigDecimal("350.00"));

        assertEquals(true, text.contains("PAY-1"));
        assertEquals(true, text.contains("350.00"));
    }

    @Test
    void failedMessageStatesTheReason() {
        String text = MessageTemplates.failed("PAY-1", "The payment is higher than the bill amount.");

        assertEquals(true, text.contains("PAY-1"));
        assertEquals(true, text.contains("The payment is higher than the bill amount."));
    }
}
