package com.paylink.paylink.integration.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.paylink.integration.callback.PaymentOutcome;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SettlementControllerTest {

    private final List<PaymentOutcome> evidence = new ArrayList<>();
    private final List<Discrepancy> discrepancies = new ArrayList<>();
    private final Map<String, PaymentStatus> payments = Map.of(
            "PAY-1", PaymentStatus.UNKNOWN,
            "PAY-2", PaymentStatus.FAILED);

    private final Reconciler reconciler = new Reconciler(
            reference -> Optional.ofNullable(payments.get(reference)),
            evidence::add,
            discrepancies::add);

    private final SettlementController controller = new SettlementController(
            new SettlementImporter(new SettlementCsvParser(), reconciler));

    @Test
    void goodFileReturnsTheReport() {
        String csv = "paymentReference,billerTransactionReference,status\n"
                + "PAY-1,TXN-1,SUCCESS\n"
                + "PAY-2,TXN-2,SUCCESS\n";

        SettlementImportResult result = controller.upload(csv);

        assertEquals(1, result.report().evidenceSent());
        assertEquals(1, result.report().discrepancies());
        assertEquals(0, result.rejected().size());
    }

    @Test
    void badLineIsReturnedAndDoesNotStopTheRest() {
        String csv = "PAY-1,TXN-1,SUCCESS\n"
                + "broken line\n"
                + "PAY-2,TXN-2,SUCCESS\n";

        SettlementImportResult result = controller.upload(csv);

        assertEquals(1, result.rejected().size());
        assertEquals(1, result.report().evidenceSent());
        assertEquals(1, result.report().discrepancies());
    }

    @Test
    void emptyBodyGivesAnEmptyReport() {
        SettlementImportResult result = controller.upload("");

        assertEquals(0, result.report().matched());
        assertEquals(0, result.report().evidenceSent());
        assertEquals(0, result.report().discrepancies());
        assertEquals(0, result.rejected().size());
    }
}
