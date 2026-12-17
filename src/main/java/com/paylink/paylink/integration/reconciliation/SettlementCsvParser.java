package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.api.BillerOutcome;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads a settlement file in CSV form (hard case 7).
 *
 * Columns: paymentReference, billerTransactionReference, status. A bad line is rejected with a
 * message and the rest of the file is still read, so one broken line never blocks the review of
 * the other payments. The format is our own assumption: the Student Brief does not define it.
 */
public class SettlementCsvParser {

    public SettlementParseResult parse(String csv) {
        List<SettlementLine> lines = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return new SettlementParseResult(lines, rejected);
        }
        String[] rows = csv.split("\\R");
        boolean firstRow = true;
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i].trim();
            if (row.isEmpty()) {
                continue;
            }
            boolean header = firstRow && row.toLowerCase().startsWith("paymentreference");
            firstRow = false;
            if (header) {
                continue;
            }
            String[] cells = row.split(",", -1);
            if (cells.length != 3) {
                rejected.add("line " + (i + 1) + ": expected 3 columns but found " + cells.length);
                continue;
            }
            String reference = cells[0].trim();
            if (reference.isEmpty()) {
                rejected.add("line " + (i + 1) + ": payment reference is empty");
                continue;
            }
            try {
                BillerOutcome outcome = BillerOutcome.valueOf(cells[2].trim().toUpperCase());
                lines.add(new SettlementLine(reference, cells[1].trim(), outcome));
            } catch (IllegalArgumentException e) {
                rejected.add("line " + (i + 1) + ": unknown status '" + cells[2].trim() + "'");
            }
        }
        return new SettlementParseResult(lines, rejected);
    }
}
