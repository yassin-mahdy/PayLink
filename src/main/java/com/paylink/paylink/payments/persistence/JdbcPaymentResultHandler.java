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

    JdbcPaymentResultHandler(JdbcTemplate jdbcTemplate, WalletService walletService, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.walletService = walletService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void handle(PaymentResult result) {
        validateResult(result);

        Optional<PaymentSnapshot> snapshot = findPayment(result.paymentReference());
        if (snapshot.isEmpty()) {
            throw new IllegalArgumentException("Payment reference was not found: " + result.paymentReference());
        }

        PaymentSnapshot payment = snapshot.get();
        switch (result.outcome()) {
            case SUCCESS -> handleSuccess(payment, result);
            case FAILED -> handleFailed(payment, result);
            case UNKNOWN -> handleUnknown(payment);
            case PENDING -> {
                // PENDING is an uncertain in-flight acknowledgement, not a confirmed outcome.
            }
        }
    }

    private void handleSuccess(PaymentSnapshot payment, PaymentResult result) {
        if (!SENT_TO_BILLER.equals(payment.currentStatus()) && !UNKNOWN.equals(payment.currentStatus())) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (transitionCompleted(result.paymentReference(), now) != 1) {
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
    }

    private void handleUnknown(PaymentSnapshot payment) {
        if (!SENT_TO_BILLER.equals(payment.currentStatus())) {
            return;
        }
        transitionUnknown(payment.paymentReference(), LocalDateTime.now(clock));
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

    protected int transitionCompleted(String paymentReference, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Completed',
                    completed_at = ?,
                    updated_at = ?,
                    failure_reason = NULL
                WHERE payment_reference = ?
                  AND current_status IN ('SentToBiller', 'Unknown')
                """, now, now, paymentReference);
    }

    protected int transitionFailed(String paymentReference, String failureReason, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Failed',
                    updated_at = ?,
                    completed_at = NULL,
                    failure_reason = ?
                WHERE payment_reference = ?
                  AND current_status IN ('SentToBiller', 'Unknown')
                """, now, failureReason, paymentReference);
    }

    protected int transitionUnknown(String paymentReference, LocalDateTime now) {
        return jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Unknown',
                    updated_at = ?,
                    completed_at = NULL
                WHERE payment_reference = ?
                  AND current_status = 'SentToBiller'
                """, now, paymentReference);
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
