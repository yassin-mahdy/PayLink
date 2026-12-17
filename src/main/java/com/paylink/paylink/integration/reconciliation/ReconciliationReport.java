package com.paylink.paylink.integration.reconciliation;

public record ReconciliationReport(int matched, int evidenceSent, int discrepancies) {
}
