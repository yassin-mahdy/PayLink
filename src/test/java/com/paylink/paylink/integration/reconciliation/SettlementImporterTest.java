package com.paylink.paylink.integration.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.callback.PaymentOutcome;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SettlementImporterTest {

    private final Map<String, PaymentStatus> payments =
            Map.of("PAY-1", PaymentStatus.UNKNOWN, "PAY-2", PaymentStatus.FAILED);
    private final List<PaymentOutcome> evidence = new ArrayList<>();
    private final List<Discrepancy> discrepancies = new ArrayList<>();
    private final Reconciler reconciler = new Reconciler(
            reference -> Optional.ofNullable(payments.get(reference)),
            evidence::add,
            discrepancies::add);
    private final SettlementImporter importer =
            new SettlementImporter(new SettlementCsvParser(), reconciler);

    @Test
    void unknownPaymentConfirmedBySettlementSendsEvidenceOnce() {
        SettlementImportResult result = importer.importFile("PAY-1,TXN-1,SUCCESS");

        assertEquals(1, result.report().evidenceSent());
        assertEquals(1, evidence.size());
        assertEquals(PaymentOutcome.Source.SETTLEMENT, evidence.get(0).source());
    }

    @Test
    void successForAFailedPaymentIsRecordedAndNothingIsSent() {
        SettlementImportResult result = importer.importFile("PAY-2,TXN-2,SUCCESS");

        assertEquals(1, result.report().discrepancies());
        assertEquals(Discrepancy.Reason.SUCCESS_FOR_FAILED_PAYMENT, discrepancies.get(0).reason());
        assertTrue(evidence.isEmpty());
    }

    @Test
    void aBrokenLineIsReportedAndTheRestOfTheFileIsStillReconciled() {
        SettlementImportResult result =
                importer.importFile("PAY-1,TXN-1,SUCCESS\nbroken line\nPAY-2,TXN-2,SUCCESS");

        assertEquals(1, result.rejected().size());
        assertTrue(result.rejected().get(0).startsWith("line 2"));
        assertEquals(1, result.report().evidenceSent());
        assertEquals(1, result.report().discrepancies());
    }

    @Test
    void emptyFileReconcilesNothing() {
        SettlementImportResult result = importer.importFile("");

        assertEquals(new ReconciliationReport(0, 0, 0), result.report());
        assertTrue(result.rejected().isEmpty());
        assertTrue(evidence.isEmpty());
        assertTrue(discrepancies.isEmpty());
    }
}
