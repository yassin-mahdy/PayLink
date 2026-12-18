package com.paylink.paylink.integration.reconciliation;

/** Where a mismatch is recorded for a person to review. */
public interface DiscrepancyLog {

    void record(Discrepancy discrepancy);
}
