package com.paylink.paylink.integration.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.callback.PaymentOutcome;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReconcilerTest {

    private final Map<String, PaymentStatus> payments = new HashMap<>();
    private final List<PaymentOutcome> evidence = new ArrayList<>();
    private final List<Discrepancy> discrepancies = new ArrayList<>();
    private final Reconciler reconciler = new Reconciler(
            reference -> Optional.ofNullable(payments.get(reference)),
            evidence::add,
            discrepancies::add);

    private SettlementLine success(String reference) {
        return new SettlementLine(reference, "TXN-" + reference, BillerOutcome.SUCCESS);
    }

    @Test
    void settlementConfirmingAnUnknownPaymentSendsEvidenceFromSettlement() {
        payments.put("PAY-1", PaymentStatus.UNKNOWN);

        ReconciliationReport report = reconciler.reconcile(List.of(success("PAY-1")));

        assertEquals(1, evidence.size());
        assertEquals("PAY-1", evidence.get(0).paymentReference());
        assertEquals(BillerOutcome.SUCCESS, evidence.get(0).outcome());
        assertEquals(PaymentOutcome.Source.SETTLEMENT, evidence.get(0).source());
        assertEquals(new ReconciliationReport(0, 1, 0), report);
    }

    @Test
    void successForAFailedPaymentIsRecordedAndNothingIsSent() {
        payments.put("PAY-2", PaymentStatus.FAILED);

        reconciler.reconcile(List.of(success("PAY-2")));

        assertTrue(evidence.isEmpty());
        assertEquals(Discrepancy.Reason.SUCCESS_FOR_FAILED_PAYMENT, discrepancies.get(0).reason());
    }

    @Test
    void successForARefundedPaymentIsRecordedAndNothingIsSent() {
        payments.put("PAY-3", PaymentStatus.REFUNDED);

        reconciler.reconcile(List.of(success("PAY-3")));

        assertTrue(evidence.isEmpty());
        assertEquals(Discrepancy.Reason.SUCCESS_FOR_REFUNDED_PAYMENT, discrepancies.get(0).reason());
    }

    @Test
    void aLineWithNoPaymentIsRecorded() {
        reconciler.reconcile(List.of(success("PAY-9")));

        assertTrue(evidence.isEmpty());
        assertEquals(Discrepancy.Reason.NO_MATCHING_PAYMENT, discrepancies.get(0).reason());
    }

    @Test
    void aCompletedPaymentThatMatchesNeedsNothing() {
        payments.put("PAY-4", PaymentStatus.COMPLETED);

        ReconciliationReport report = reconciler.reconcile(List.of(success("PAY-4")));

        assertTrue(evidence.isEmpty());
        assertTrue(discrepancies.isEmpty());
        assertEquals(new ReconciliationReport(1, 0, 0), report);
    }

    @Test
    void aCompletedPaymentThatTheSettlementDoesNotConfirmIsRecorded() {
        payments.put("PAY-5", PaymentStatus.COMPLETED);

        reconciler.reconcile(List.of(new SettlementLine("PAY-5", "TXN-5", BillerOutcome.FAILED)));

        assertTrue(evidence.isEmpty());
        assertEquals(Discrepancy.Reason.COMPLETED_BUT_NOT_SETTLED, discrepancies.get(0).reason());
    }

    @Test
    void aWholeFileIsCountedLineByLine() {
        payments.put("A", PaymentStatus.UNKNOWN);
        payments.put("B", PaymentStatus.FAILED);
        payments.put("C", PaymentStatus.COMPLETED);

        ReconciliationReport report = reconciler.reconcile(
                List.of(success("A"), success("B"), success("C"), success("D")));

        assertEquals(new ReconciliationReport(1, 1, 2), report);
    }
}
