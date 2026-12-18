package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.callback.PaymentOutcome;
import com.paylink.paylink.integration.callback.PaymentOutcomeSink;
import java.util.List;
import java.util.Optional;

/**
 * Compares a settlement file with PayLink payments (hard case 7).
 *
 * It only reads payments and records mismatches. It never changes a payment status and never
 * moves money. The one thing it may do is send evidence to Payments for an Unknown payment that the
 * settlement confirms; Payments decides what to do with it.
 */
public class Reconciler {

    private final PaymentStatusLookup payments;
    private final PaymentOutcomeSink sink;
    private final DiscrepancyLog log;

    public Reconciler(PaymentStatusLookup payments, PaymentOutcomeSink sink, DiscrepancyLog log) {
        this.payments = payments;
        this.sink = sink;
        this.log = log;
    }

    public ReconciliationReport reconcile(List<SettlementLine> lines) {
        int matched = 0;
        int evidence = 0;
        int discrepancies = 0;
        for (SettlementLine line : lines) {
            Optional<PaymentStatus> status = payments.find(line.paymentReference());
            if (status.isEmpty()) {
                record(line, Discrepancy.Reason.NO_MATCHING_PAYMENT, "No payment with this reference");
                discrepancies++;
            } else if (line.settledOutcome() == BillerOutcome.SUCCESS) {
                switch (status.get()) {
                    case UNKNOWN -> {
                        sendEvidence(line);
                        evidence++;
                    }
                    case FAILED -> {
                        record(line, Discrepancy.Reason.SUCCESS_FOR_FAILED_PAYMENT,
                                "Settlement says success but the payment is Failed");
                        discrepancies++;
                    }
                    case REFUNDED -> {
                        record(line, Discrepancy.Reason.SUCCESS_FOR_REFUNDED_PAYMENT,
                                "Settlement says success but the payment is Refunded");
                        discrepancies++;
                    }
                    default -> matched++;
                }
            } else if (status.get() == PaymentStatus.COMPLETED) {
                record(line, Discrepancy.Reason.COMPLETED_BUT_NOT_SETTLED,
                        "Payment is Completed but the settlement does not confirm it");
                discrepancies++;
            } else {
                matched++;
            }
        }
        return new ReconciliationReport(matched, evidence, discrepancies);
    }

    private void sendEvidence(SettlementLine line) {
        sink.accept(new PaymentOutcome(
                line.paymentReference(),
                BillerOutcome.SUCCESS,
                line.billerTransactionReference(),
                null,
                "Confirmed by settlement file",
                PaymentOutcome.Source.SETTLEMENT,
                "SETTLEMENT-" + line.paymentReference()));
    }

    private void record(SettlementLine line, Discrepancy.Reason reason, String message) {
        log.record(new Discrepancy(line.paymentReference(), reason, message));
    }
}
