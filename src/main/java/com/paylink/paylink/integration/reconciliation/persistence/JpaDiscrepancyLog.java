package com.paylink.paylink.integration.reconciliation.persistence;

import com.paylink.paylink.integration.reconciliation.Discrepancy;
import com.paylink.paylink.integration.reconciliation.DiscrepancyLog;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Keeps mismatches in the reconciliation_discrepancies table (migration V3) for a person to review.
 * The same payment and reason are kept once, so importing the same file again adds nothing.
 */
public class JpaDiscrepancyLog implements DiscrepancyLog {

    private final DiscrepancyRepository repository;

    public JpaDiscrepancyLog(DiscrepancyRepository repository) {
        this.repository = repository;
    }

    @Override
    public void record(Discrepancy discrepancy) {
        String reason = discrepancy.reason().name();
        if (repository.existsByPaymentReferenceAndReason(discrepancy.paymentReference(), reason)) {
            return;
        }
        try {
            repository.saveAndFlush(
                    new DiscrepancyRecord(discrepancy.paymentReference(), reason, discrepancy.message()));
        } catch (DataIntegrityViolationException e) {
            // The same mismatch was recorded at the same moment. One row is what we want.
        }
    }
}
