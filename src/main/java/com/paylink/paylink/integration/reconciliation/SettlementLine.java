package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.api.BillerOutcome;

/** One line of a biller settlement file. */
public record SettlementLine(
        String paymentReference,
        String billerTransactionReference,
        BillerOutcome settledOutcome) {
}
