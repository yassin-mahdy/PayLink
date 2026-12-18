package com.paylink.paylink.integration.reconciliation;

import java.util.List;

/** The reconciliation report plus a message for every line of the file that could not be read. */
public record SettlementImportResult(ReconciliationReport report, List<String> rejected) {

    public SettlementImportResult {
        rejected = List.copyOf(rejected);
    }
}
