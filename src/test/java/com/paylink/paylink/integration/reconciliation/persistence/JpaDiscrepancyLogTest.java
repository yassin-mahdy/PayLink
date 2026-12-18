package com.paylink.paylink.integration.reconciliation.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.paylink.integration.reconciliation.Discrepancy;
import com.paylink.paylink.integration.reconciliation.DiscrepancyLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaDiscrepancyLogTest {

    @Autowired
    private DiscrepancyLog log;

    @Autowired
    private DiscrepancyRepository repository;

    private static Discrepancy discrepancy(String reference, Discrepancy.Reason reason) {
        return new Discrepancy(reference, reason, "Settlement says success but the payment is Failed");
    }

    @Test
    void aDiscrepancyIsKeptForReviewAndStartsOpen() {
        log.record(discrepancy("PAY-1", Discrepancy.Reason.SUCCESS_FOR_FAILED_PAYMENT));

        var saved = repository.findByPaymentReference("PAY-1");
        assertEquals(1, saved.size());
        assertEquals("SUCCESS_FOR_FAILED_PAYMENT", saved.get(0).getReason());
        assertEquals("Settlement says success but the payment is Failed", saved.get(0).getMessage());
        assertEquals("OPEN", saved.get(0).getStatus());
    }

    @Test
    void theSameMismatchFoundAgainIsKeptOnce() {
        log.record(discrepancy("PAY-2", Discrepancy.Reason.NO_MATCHING_PAYMENT));
        log.record(discrepancy("PAY-2", Discrepancy.Reason.NO_MATCHING_PAYMENT));

        assertEquals(1, repository.findByPaymentReference("PAY-2").size());
    }

    @Test
    void differentMismatchesOfOnePaymentAreAllKept() {
        log.record(discrepancy("PAY-3", Discrepancy.Reason.SUCCESS_FOR_FAILED_PAYMENT));
        log.record(discrepancy("PAY-3", Discrepancy.Reason.COMPLETED_BUT_NOT_SETTLED));

        assertEquals(2, repository.findByPaymentReference("PAY-3").size());
    }
}
