package com.paylink.paylink.payments;

import com.paylink.paylink.integration.adapter.BillerAdapter;
import com.paylink.paylink.integration.adapter.BillerAdapterFactory;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.ConfirmedStatusCheck;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.StatusRequeryClaim;
import java.time.Clock;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(
        name = "payments.unknown-requery.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class UnknownPaymentRequeryService {

    private static final Logger LOG = LoggerFactory.getLogger(UnknownPaymentRequeryService.class);
    private final JdbcPaymentStore paymentStore;
    private final BillerAdapterFactory adapterFactory;
    private final PaymentResultHandler resultHandler;
    private final Clock clock;

    public UnknownPaymentRequeryService(
            JdbcPaymentStore paymentStore,
            BillerAdapterFactory adapterFactory,
            PaymentResultHandler resultHandler,
            Clock clock) {
        this.paymentStore = paymentStore;
        this.adapterFactory = adapterFactory;
        this.resultHandler = resultHandler;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 10_000)
    public void requeryDueUnknownPayments() {
        for (ConfirmedStatusCheck response : paymentStore.findConfirmedStatusChecks()) {
            try {
                applyConfirmedResponse(response);
            } catch (RuntimeException exception) {
                LOG.error("Could not recover confirmed status response for payment {}",
                        response.paymentReference(), exception);
            }
        }

        LocalDateTime now = LocalDateTime.now(clock);
        for (JdbcPaymentStore.UnknownPaymentCandidate candidate : paymentStore.findUnknownPayments()) {
            if (!isDue(candidate, now)) {
                continue;
            }
            try {
                paymentStore.claimUnknownStatusCheck(candidate.paymentReference(), now)
                        .ifPresent(claim -> checkStatus(claim, now));
            } catch (RuntimeException exception) {
                LOG.error("Could not process status re-query for payment {}",
                        candidate.paymentReference(), exception);
            }
        }
    }

    private void checkStatus(StatusRequeryClaim claim, LocalDateTime requestedAt) {
        BillerPaymentResult response;
        try {
            BillerAdapter adapter = adapterFactory.forBiller(claim.billerCode());
            response = adapter.checkPaymentStatus(new BillerStatusRequest(
                    claim.paymentReference(), claim.billerCode(), null));
            if (response == null || response.outcome() == null) {
                response = new BillerPaymentResult(
                        BillerOutcome.UNKNOWN, null, "BAD_STATUS_RESPONSE",
                        "The biller returned no payment status");
            }
        } catch (RuntimeException exception) {
            LOG.warn("Status re-query outcome is uncertain for payment {}",
                    claim.paymentReference(), exception);
            response = new BillerPaymentResult(
                    BillerOutcome.UNKNOWN, null, "STATUS_QUERY_UNCERTAIN",
                    "The biller status could not be confirmed");
        }

        if (response.outcome() == BillerOutcome.SUCCESS || response.outcome() == BillerOutcome.FAILED) {
            paymentStore.recordConfirmedStatusCheckResponse(
                    claim,
                    response.outcome().name(),
                    response.billerTransactionReference(),
                    response.errorCode(),
                    response.message(),
                    LocalDateTime.now(clock));
            resultHandler.handleStatusRequeryResult(
                    paymentResult(claim.paymentReference(), claim.attemptNumber(), response),
                    claim.attemptNumber());
            return;
        }

        paymentStore.completeUnknownStatusCheck(
                claim,
                response.outcome().name(),
                response.errorCode(),
                response.message(),
                LocalDateTime.now(clock));
    }

    private void applyConfirmedResponse(ConfirmedStatusCheck response) {
        BillerOutcome outcome = BillerOutcome.valueOf(response.outcome());
        resultHandler.handleStatusRequeryResult(
                new PaymentResult(
                        response.paymentReference(),
                        "STATUS-REQUERY-" + response.attemptNumber(),
                        outcome,
                        response.billerTransactionReference(),
                        response.responseCode(),
                        response.responseMessage()),
                response.attemptNumber());
    }

    private static PaymentResult paymentResult(
            String paymentReference, int attemptNumber, BillerPaymentResult response) {
        return new PaymentResult(
                paymentReference,
                "STATUS-REQUERY-" + attemptNumber,
                response.outcome(),
                response.billerTransactionReference(),
                response.errorCode(),
                response.message());
    }

    private static boolean isDue(
            JdbcPaymentStore.UnknownPaymentCandidate candidate, LocalDateTime now) {
        if (candidate.pendingStatusCheckCount() > 0) {
            return true;
        }
        if (candidate.statusCheckCount() >= 3) {
            return false;
        }
        LocalDateTime previousCheck = candidate.lastRequestedAt() == null
                ? candidate.unknownSince()
                : candidate.lastRequestedAt();
        int delayMinutes = switch (candidate.statusCheckCount()) {
            case 0 -> 1;
            case 1 -> 5;
            case 2 -> 15;
            default -> throw new IllegalStateException(
                    "Unexpected status-check count: " + candidate.statusCheckCount());
        };
        return !now.isBefore(previousCheck.plusMinutes(delayMinutes));
    }
}
