package com.paylink.paylink.integration.reconciliation;

import java.util.List;

/** What the settlement parser found: the usable lines and a message for each rejected line. */
public record SettlementParseResult(List<SettlementLine> lines, List<String> rejected) {

    public SettlementParseResult {
        lines = List.copyOf(lines);
        rejected = List.copyOf(rejected);
    }
}
