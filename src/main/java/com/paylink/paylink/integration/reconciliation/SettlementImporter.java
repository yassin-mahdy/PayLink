package com.paylink.paylink.integration.reconciliation;

/**
 * Takes the text of a settlement file, reads it and reconciles the good lines (hard case 7).
 * Bad lines are returned to the caller and never stop the rest of the file. Like the reconciler,
 * it never changes a payment status.
 */
public class SettlementImporter {

    private final SettlementCsvParser parser;
    private final Reconciler reconciler;

    public SettlementImporter(SettlementCsvParser parser, Reconciler reconciler) {
        this.parser = parser;
        this.reconciler = reconciler;
    }

    public SettlementImportResult importFile(String csv) {
        SettlementParseResult parsed = parser.parse(csv);
        ReconciliationReport report = reconciler.reconcile(parsed.lines());
        return new SettlementImportResult(report, parsed.rejected());
    }
}
