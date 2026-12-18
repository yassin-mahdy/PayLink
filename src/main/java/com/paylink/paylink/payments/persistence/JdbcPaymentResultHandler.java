package com.paylink.paylink.payments.persistence;

import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import com.paylink.paylink.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JdbcPaymentResultHandler implements PaymentResultHandler {

    private static final String SENT_TO_BILLER = "SentToBiller";
    private static final String UNKNOWN = "Unknown";
    private static final int FAILURE_REASON_MAX_LENGTH = 500;

    private final JdbcTemplate jdbcTemplate;
    private final WalletService walletService;
    private final Clock clock;

    @Autowired
    public JdbcPaymentResultHandler(JdbcTemplate jdbcTemplate, WalletService walletService) {
        this(jdbcTemplate, walletService, Clock.systemUTC());
    }

    private static String resultReason(PaymentResult result, String defaultReason) {
        boolean hasCode = result.errorCode() != null && !result.errorCode().isBlank();
        boolean hasMessage = result.message() != null && !result.message().isBlank();
        if (hasCode && hasMessage) {
            return historyReason(result.errorCode().trim() + ": " + result.message().trim(), defaultReason);
        }
        if (hasMessage) {
            return historyReason(result.message().trim(), defaultReason);
        }
        if (hasCode) {
            return historyReason(result.errorCode().trim(), defaultReason);
        }
        return defaultReason;
    }

    JdbcPaymentResultHandler(JdbcTemplate jdbcTemplate, WalletService walletService, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.walletService = walletService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void handle(PaymentResult result) {
        process(result);
    }

    @Override
    @Transactional
    public void handleStatusRequeryResult(PaymentResult result, int attemptNumber) {
        validateResult(result);
        if (result.outcome() != BillerOutcome.SUCCESS && result.outcome() != BillerOutcome.FAILED) {
            throw new IllegalArgumentException("A status re-query result must be confirmed");
        }
        process(result);
        completeStatusRequeryAttempt(result, attemptNumber);
    }

    private void process(PaymentResult result) {
        validateResult(result);

        Optional<PaymentSnapshot> snapshot = findPayment(result.paymentReference());
        if (snapshot.isEmpty()) {
            throw new IllegalArgumentException("Payment reference was not found: " + result.paymentReference());
        }

        PaymentSnapshot payment = snapshot.get();
        switch (result.outcome()) {
            case SUCCESS -> handleSuccess(payment, result);
            case FAILED -> handleFailed(payment, result);
            case UNKNOWN -> handleUnknown(payment, result);
            case PENDING -> {
                // PENDING is an uncertain in-flight acknowledgement, not a confirmed outcome.
            }
        }
    }

    private void completeStatusRequeryAttempt(PaymentResult result, int attemptNumber) {
        String outcome = result.outcome().name();
        int rows = jdbcTemplate.update("""
                UPDATE payment_attempts
                SET attempt_outcome = ?, responded_at = COALESCE(responded_at, ?),
                    claim_expires_at = NULL
                WHERE payment_id = (
                    SELECT payment_id FROM payments WHERE payment_reference = ?
                )
                  AND attempt_number = ? AND attempt_kind = 'STATUS_CHECK'
                  AND attempt_outcome IN (?, ?)
                """,
                outcome,
                LocalDateTime.now(clock),
                result.paymentReference(),
                attemptNumber,
                "RESPONSE_" + outcome,
                outcome);
        if (rows != 1) {
            throw new IllegalStateException(
                    "Confirmed status-check attempt could not be completed for payment "
                            + result.paymentReference());
        }
    }

    private void handleSuccess(PaymentSnapshot payment, PaymentResult result) {
        if (!SENT_TO_BILLER.equals(payment.currentStatus()) && !UNKNOWN.equals(payment.currentStatus())) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        int transitioned = transitionCompleted(
                result.paymentReference(), now, resultReason(result, "Biller confirmed payment"));
        if (transitioned != 1) {
            return;
        }

        walletService.captureHeldFunds(result.paymentReference());
        if (payment.agentAccountId() != null
                && payment.commissionAmount() != null
                && payment.commissionAmount().signum() > 0) {
            walletService.creditAgentCommission(
                    payment.agentAccountId(),
                    payment.commissionAmount(),
                    result.paymentReference());
        }
    }

    private void handleFailed(PaymentSnapshot payment, PaymentResult result) {
        if (!SENT_TO_BILLER.equals(payment.currentStatus()) && !UNKNOWN.equals(payment.currentStatus())) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (transitionFailed(result.paymentReference(), failureReason(result), now) != 1) {
            return;
        }

        walletService.releaseHeldFunds(result.paymentReference());
        if (transitionRefunded(
                result.paymentReference(),
                "Held funds released after: " + failureReason(result),
                now) != 1) {
            throw new IllegalStateException(
                    "Payment " + result.paymentReference() + " could not transition from Failed to Refunded");
        }
    }

    private void handleUnknown(PaymentSnapshot payment, PaymentResult result) {
        if (!SENT_TO_BILLER.equals(payment.currentStatus())) {
            return;
        }
        String reason = resultReason(result, "Biller outcome is uncertain");
        transitionUnknown(payment.paymentReference(), LocalDateTime.now(clock), reason);
    }

    protected Optional<PaymentSnapshot> findPayment(String paymentReference) {
        try {
            PaymentSnapshot payment = jdbcTemplate.queryForObject("""
                    SELECT payment_reference, payment_id, agent_account_id, commission_amount, current_status
                    FROM payments
                    WHERE payment_reference = ?
                    """,
                    (resultSet, rowNumber) -> new PaymentSnapshot(
                            resultSet.getString("payment_reference"),
                            resultSet.getLong("payment_id"),
                            (Long) resultSet.getObject("agent_account_id"),
                            resultSet.getBigDecimal("commission_amount"),
                            resultSet.getString("current_status")),
                    paymentReference);
            return Optional.of(payment);
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    @Transactional
    protected int transitionCompleted(String paymentReference, LocalDateTime now) {
        return transitionToFinalStatus(
                paymentReference, "Completed", "Biller confirmed payment", now, "PAYMENT_RESULT");
    }

    @Transactional
    protected int transitionCompleted(
            String paymentReference, LocalDateTime now, String reason) {
        return transitionToFinalStatus(
                paymentReference,
                "Completed",
                historyReason(reason, "Biller confirmed payment"),
                now,
                "PAYMENT_RESULT");
    }

    private int transitionToFinalStatus(
            String paymentReference, String targetStatus, String reason, LocalDateTime now, String source) {
        for (String fromStatus : new String[] {SENT_TO_BILLER, UNKNOWN}) {
            int rows;
            if ("Completed".equals(targetStatus)) {
                rows = jdbcTemplate.update("""
                        UPDATE payments
                        SET current_status = 'Completed',
                            completed_at = ?,
                            updated_at = ?,
                            failure_reason = NULL
                        WHERE payment_reference = ? AND current_status = ?
                        """, now, now, paymentReference, fromStatus);
            } else {
                rows = jdbcTemplate.update("""
                        UPDATE payments
                        SET current_status = 'Failed',
                            updated_at = ?,
                            completed_at = NULL,
                            failure_reason = ?
                        WHERE payment_reference = ? AND current_status = ?
                        """, now, reason, paymentReference, fromStatus);
            }
            if (rows == 1) {
                recordTransition(paymentReference, fromStatus, targetStatus, source, reason, now);
                return 1;
            }
        }
        return 0;
    }

    @Transactional
    protected int transitionFailed(String paymentReference, String failureReason, LocalDateTime now) {
        return transitionToFinalStatus(
                paymentReference, "Failed", failureReason, now, "PAYMENT_RESULT");
    }

    @Transactional
    protected int transitionRefunded(String paymentReference, String reason, LocalDateTime now) {
        int rows = jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Refunded', updated_at = ?
                WHERE payment_reference = ? AND current_status = 'Failed'
                """, now, paymentReference);
        if (rows == 1) {
            recordTransition(paymentReference, "Failed", "Refunded",
                    "PAYMENT_RESULT", historyReason(reason, "Held funds released"), now);
        }
        return rows;
    }

    @Transactional
    protected int transitionUnknown(String paymentReference, LocalDateTime now) {
        return transitionUnknown(paymentReference, now, "Biller outcome is uncertain");
    }

    @Transactional
    protected int transitionUnknown(
            String paymentReference, LocalDateTime now, String reason) {
        int rows = jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Unknown',
                    updated_at = ?,
                    completed_at = NULL
                WHERE payment_reference = ?
                  AND current_status = 'SentToBiller'
                """, now, paymentReference);
        if (rows == 1) {
            recordTransition(paymentReference, "SentToBiller", "Unknown",
                    "PAYMENT_RESULT", reason, now);
        }
        return rows;
    }

    private void recordTransition(
            String paymentReference,
            String fromStatus,
            String toStatus,
            String source,
            String reason,
            LocalDateTime changedAt) {
        Long paymentId = jdbcTemplate.queryForObject(
                "SELECT payment_id FROM payments WHERE payment_reference = ?",
                Long.class,
                paymentReference);
        Integer sequence = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(sequence_number), 0) + 1
                FROM payment_status_history
                WHERE payment_id = ?
                """, Integer.class, paymentId);
        jdbcTemplate.update("""
                INSERT INTO payment_status_history (
                    payment_id, sequence_number, from_status, to_status,
                    event_source, reason, changed_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                paymentId,
                sequence,
                fromStatus,
                toStatus,
                source,
                historyReason(reason, "Payment outcome processed"),
                changedAt);
    }

    private static String historyReason(String reason, String defaultReason) {
        String normalized = reason == null || reason.isBlank() ? defaultReason : reason.trim();
        return normalized.length() <= FAILURE_REASON_MAX_LENGTH
                ? normalized
                : normalized.substring(0, FAILURE_REASON_MAX_LENGTH);
    }

    private static void validateResult(PaymentResult result) {
        if (result == null) {
            throw new IllegalArgumentException("Payment result is required");
        }
        if (result.paymentReference() == null || result.paymentReference().isBlank()) {
            throw new IllegalArgumentException("Payment reference is required");
        }
        if (result.outcome() == null) {
            throw new IllegalArgumentException("Biller outcome is required");
        }
    }

    private static String failureReason(PaymentResult result) {
        boolean hasCode = result.errorCode() != null && !result.errorCode().isBlank();
        boolean hasMessage = result.message() != null && !result.message().isBlank();
        String failureReason;
        if (hasCode && hasMessage) {
            failureReason = result.errorCode().trim() + ": " + result.message().trim();
        } else if (hasMessage) {
            failureReason = result.message().trim();
        } else if (hasCode) {
            failureReason = result.errorCode().trim();
        } else {
            failureReason = "Biller payment failed";
        }
        return failureReason.length() <= FAILURE_REASON_MAX_LENGTH
                ? failureReason
                : failureReason.substring(0, FAILURE_REASON_MAX_LENGTH);
    }

    protected record PaymentSnapshot(
            String paymentReference,
            Long paymentId,
            Long agentAccountId,
            BigDecimal commissionAmount,
            String currentStatus) {
    }
}
