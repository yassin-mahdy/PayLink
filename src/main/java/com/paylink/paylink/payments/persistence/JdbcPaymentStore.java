package com.paylink.paylink.payments.persistence;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcPaymentStore {

    private static final Duration STATUS_CHECK_CLAIM_LEASE = Duration.ofSeconds(30);
    private static final String PAYMENT_COLUMNS = """
            p.payment_id, p.customer_account_id, p.agent_account_id, p.service_id,
            p.fee_rule_id, p.payment_reference, p.customer_service_reference,
            p.bill_amount, p.fee_amount, p.total_amount, p.commission_amount,
            p.current_status, p.failure_reason, b.biller_code, bs.service_code
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<PaymentRecord> findByIdempotencyKey(long customerAccountId, String idempotencyKey) {
        List<PaymentRecord> payments = jdbcTemplate.query("""
                SELECT %s, k.request_fingerprint
                FROM payment_idempotency_keys k
                JOIN payments p ON p.payment_id = k.payment_id
                JOIN biller_services bs ON bs.service_id = p.service_id
                JOIN billers b ON b.biller_id = bs.biller_id
                WHERE k.customer_account_id = ? AND k.idempotency_key = ?
                """.formatted(PAYMENT_COLUMNS),
                (resultSet, rowNumber) -> new PaymentRecord(
                        resultSet.getLong("payment_id"),
                        resultSet.getLong("customer_account_id"),
                        (Long) resultSet.getObject("agent_account_id"),
                        resultSet.getLong("service_id"),
                        resultSet.getLong("fee_rule_id"),
                        resultSet.getString("payment_reference"),
                        resultSet.getString("customer_service_reference"),
                        resultSet.getBigDecimal("bill_amount"),
                        resultSet.getBigDecimal("fee_amount"),
                        resultSet.getBigDecimal("total_amount"),
                        resultSet.getBigDecimal("commission_amount"),
                        resultSet.getString("current_status"),
                        resultSet.getString("failure_reason"),
                        resultSet.getString("biller_code"),
                        resultSet.getString("service_code"),
                        resultSet.getString("request_fingerprint")),
                customerAccountId, idempotencyKey);
        return singleOrEmpty(payments);
    }

    public Optional<PaymentRecord> findByReference(String paymentReference) {
        List<PaymentRecord> payments = jdbcTemplate.query("""
                SELECT %s, NULL AS request_fingerprint
                FROM payments p
                JOIN biller_services bs ON bs.service_id = p.service_id
                JOIN billers b ON b.biller_id = bs.biller_id
                WHERE p.payment_reference = ?
                """.formatted(PAYMENT_COLUMNS),
                (resultSet, rowNumber) -> new PaymentRecord(
                        resultSet.getLong("payment_id"),
                        resultSet.getLong("customer_account_id"),
                        (Long) resultSet.getObject("agent_account_id"),
                        resultSet.getLong("service_id"),
                        resultSet.getLong("fee_rule_id"),
                        resultSet.getString("payment_reference"),
                        resultSet.getString("customer_service_reference"),
                        resultSet.getBigDecimal("bill_amount"),
                        resultSet.getBigDecimal("fee_amount"),
                        resultSet.getBigDecimal("total_amount"),
                        resultSet.getBigDecimal("commission_amount"),
                        resultSet.getString("current_status"),
                        resultSet.getString("failure_reason"),
                        resultSet.getString("biller_code"),
                        resultSet.getString("service_code"),
                        resultSet.getString("request_fingerprint")),
                paymentReference);
        return singleOrEmpty(payments);
    }

    @Transactional
    public long createPayment(
            PaymentCreation payment,
            String idempotencyKey,
            String requestFingerprint,
            LocalDateTime createdAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        PreparedStatementCreator insertPayment = connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO payments (
                        customer_account_id, agent_account_id, service_id, fee_rule_id,
                        payment_reference, customer_service_reference, bill_amount, fee_amount,
                        total_amount, commission_amount, current_status, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Initiated', ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, payment.customerAccountId());
            if (payment.agentAccountId() == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, payment.agentAccountId());
            }
            statement.setLong(3, payment.serviceId());
            statement.setLong(4, payment.feeRuleId());
            statement.setString(5, payment.paymentReference());
            statement.setString(6, payment.customerServiceReference());
            statement.setBigDecimal(7, payment.billAmount());
            statement.setBigDecimal(8, payment.feeAmount());
            statement.setBigDecimal(9, payment.totalAmount());
            statement.setBigDecimal(10, payment.commissionAmount());
            statement.setObject(11, createdAt);
            statement.setObject(12, createdAt);
            return statement;
        };
        jdbcTemplate.update(insertPayment, keyHolder);
        Number generatedId = keyHolder.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("The database did not return the new payment ID");
        }
        long paymentId = generatedId.longValue();
        insertStatusHistory(
                paymentId, 1, null, "Initiated", "PAYMENT_PROCESSING", "Payment created", createdAt);
        jdbcTemplate.update("""
                INSERT INTO payment_idempotency_keys (
                    customer_account_id, payment_id, idempotency_key, request_fingerprint, created_at
                )
                VALUES (?, ?, ?, ?, ?)
                """, payment.customerAccountId(), paymentId, idempotencyKey, requestFingerprint, createdAt);
        return paymentId;
    }

    @Transactional
    public void markFundsHeld(String paymentReference, LocalDateTime updatedAt) {
        int rows = jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'FundsHeld', updated_at = ?
                WHERE payment_reference = ? AND current_status = 'Initiated'
                """, updatedAt, paymentReference);
        requireOneRow(rows, paymentReference, "FundsHeld");
        recordTransition(paymentReference, "Initiated", "FundsHeld",
                "PAYMENT_PROCESSING", "Wallet funds reserved", updatedAt);
    }

    /**
     * Acquires the payment row for the reservation transaction and advances only if it is still
     * unclaimed. The update lock is held until the surrounding transaction commits or rolls back.
     */
    public boolean claimInitiated(String paymentReference) {
        return jdbcTemplate.update("""
                UPDATE payments
                SET updated_at = updated_at
                WHERE payment_reference = ? AND current_status = 'Initiated'
                """, paymentReference) == 1;
    }

    @Transactional
    public void markSentToBiller(String paymentReference, LocalDateTime updatedAt) {
        int rows = jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'SentToBiller', updated_at = ?
                WHERE payment_reference = ? AND current_status = 'FundsHeld'
                """, updatedAt, paymentReference);
        requireOneRow(rows, paymentReference, "SentToBiller");
        recordTransition(paymentReference, "FundsHeld", "SentToBiller",
                "PAYMENT_PROCESSING", "Payment submitted to biller", updatedAt);
    }

    @Transactional
    public boolean rejectInitiated(String paymentReference, String reason, LocalDateTime updatedAt) {
        int rows = jdbcTemplate.update("""
                UPDATE payments
                SET current_status = 'Rejected', failure_reason = ?, updated_at = ?
                WHERE payment_reference = ? AND current_status = 'Initiated'
                """, reason, updatedAt, paymentReference);
        if (rows == 1) {
            recordTransition(paymentReference, "Initiated", "Rejected",
                    "PAYMENT_PROCESSING", reason, updatedAt);
        }
        return rows == 1;
    }

    public List<UnknownPaymentCandidate> findUnknownPayments() {
        return jdbcTemplate.query("""
                SELECT p.payment_id, p.payment_reference, b.biller_code, p.updated_at,
                       COALESCE(a.status_check_count, 0) AS status_check_count,
                       a.last_requested_at, COALESCE(a.pending_status_check_count, 0)
                           AS pending_status_check_count
                FROM payments p
                JOIN biller_services bs ON bs.service_id = p.service_id
                JOIN billers b ON b.biller_id = bs.biller_id
                LEFT JOIN (
                    SELECT payment_id, COUNT(*) AS status_check_count,
                           MAX(requested_at) AS last_requested_at,
                           SUM(CASE WHEN attempt_outcome = 'PENDING' THEN 1 ELSE 0 END)
                               AS pending_status_check_count
                    FROM payment_attempts
                    WHERE attempt_kind = 'STATUS_CHECK'
                    GROUP BY payment_id
                ) a ON a.payment_id = p.payment_id
                WHERE p.current_status = 'Unknown'
                """,
                (resultSet, rowNumber) -> new UnknownPaymentCandidate(
                        resultSet.getLong("payment_id"),
                        resultSet.getString("payment_reference"),
                        resultSet.getString("biller_code"),
                        resultSet.getTimestamp("updated_at").toLocalDateTime(),
                        resultSet.getInt("status_check_count"),
                        resultSet.getTimestamp("last_requested_at") == null
                                ? null
                                : resultSet.getTimestamp("last_requested_at").toLocalDateTime(),
                        resultSet.getInt("pending_status_check_count")));
    }

    @Transactional
    public Optional<StatusRequeryClaim> claimUnknownStatusCheck(
            String paymentReference, LocalDateTime requestedAt) {
        if (jdbcTemplate.update("""
                UPDATE payments
                SET updated_at = updated_at
                WHERE payment_reference = ? AND current_status = 'Unknown'
                """, paymentReference) != 1) {
            return Optional.empty();
        }

        UnknownPaymentCandidate payment = jdbcTemplate.queryForObject("""
                SELECT p.payment_id, p.payment_reference, b.biller_code, p.updated_at,
                       COALESCE(a.status_check_count, 0) AS status_check_count,
                       a.last_requested_at, COALESCE(a.pending_status_check_count, 0)
                           AS pending_status_check_count
                FROM payments p
                JOIN biller_services bs ON bs.service_id = p.service_id
                JOIN billers b ON b.biller_id = bs.biller_id
                LEFT JOIN (
                    SELECT payment_id, COUNT(*) AS status_check_count,
                           MAX(requested_at) AS last_requested_at,
                           SUM(CASE WHEN attempt_outcome = 'PENDING' THEN 1 ELSE 0 END)
                               AS pending_status_check_count
                    FROM payment_attempts
                    WHERE attempt_kind = 'STATUS_CHECK'
                    GROUP BY payment_id
                ) a ON a.payment_id = p.payment_id
                WHERE p.payment_reference = ? AND p.current_status = 'Unknown'
                """,
                (resultSet, rowNumber) -> new UnknownPaymentCandidate(
                        resultSet.getLong("payment_id"),
                        resultSet.getString("payment_reference"),
                        resultSet.getString("biller_code"),
                        resultSet.getTimestamp("updated_at").toLocalDateTime(),
                        resultSet.getInt("status_check_count"),
                        resultSet.getTimestamp("last_requested_at") == null
                                ? null
                                : resultSet.getTimestamp("last_requested_at").toLocalDateTime(),
                        resultSet.getInt("pending_status_check_count")),
                paymentReference);

        Integer confirmedResponses = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM payment_attempts
                WHERE payment_id = ? AND attempt_kind = 'STATUS_CHECK'
                  AND attempt_outcome IN ('RESPONSE_SUCCESS', 'RESPONSE_FAILED')
                """, Integer.class, payment.paymentId());
        if (confirmedResponses != null && confirmedResponses > 0) {
            return Optional.empty();
        }

        List<PendingStatusCheck> pendingChecks = jdbcTemplate.query("""
                SELECT attempt_id, attempt_number, requested_at, claim_expires_at
                FROM payment_attempts
                WHERE payment_id = ? AND attempt_kind = 'STATUS_CHECK'
                  AND attempt_outcome = 'PENDING'
                ORDER BY attempt_number
                """,
                (resultSet, rowNumber) -> new PendingStatusCheck(
                        resultSet.getLong("attempt_id"),
                        resultSet.getInt("attempt_number"),
                        resultSet.getTimestamp("requested_at").toLocalDateTime(),
                        resultSet.getTimestamp("claim_expires_at") == null
                                ? null
                                : resultSet.getTimestamp("claim_expires_at").toLocalDateTime()),
                payment.paymentId());
        if (!pendingChecks.isEmpty()) {
            PendingStatusCheck pending = pendingChecks.get(0);
            LocalDateTime claimExpiresAt = pending.claimExpiresAt() == null
                    ? pending.requestedAt().plus(STATUS_CHECK_CLAIM_LEASE)
                    : pending.claimExpiresAt();
            if (requestedAt.isBefore(claimExpiresAt)) {
                return Optional.empty();
            }
            int rows = jdbcTemplate.update("""
                    UPDATE payment_attempts
                    SET claim_expires_at = ?
                    WHERE attempt_id = ? AND attempt_outcome = 'PENDING'
                    """, requestedAt.plus(STATUS_CHECK_CLAIM_LEASE), pending.attemptId());
            if (rows != 1) {
                return Optional.empty();
            }
            return Optional.of(new StatusRequeryClaim(
                    payment.paymentId(), pending.attemptNumber(),
                    payment.paymentReference(), payment.billerCode()));
        }

        int checks = payment.statusCheckCount();
        if (checks >= 3) {
            return Optional.empty();
        }
        LocalDateTime previousCheck = payment.lastRequestedAt() == null
                ? payment.unknownSince()
                : payment.lastRequestedAt();
        int delayMinutes = switch (checks) {
            case 0 -> 1;
            case 1 -> 5;
            case 2 -> 15;
            default -> throw new IllegalStateException("Unexpected status-check count: " + checks);
        };
        if (requestedAt.isBefore(previousCheck.plusMinutes(delayMinutes))) {
            return Optional.empty();
        }

        Integer attemptNumber = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(attempt_number), 0) + 1
                FROM payment_attempts
                WHERE payment_id = ?
                """, Integer.class, payment.paymentId());
        int rows = jdbcTemplate.update("""
                INSERT INTO payment_attempts (
                    payment_id, biller_id, attempt_number, attempt_kind,
                    request_reference, attempt_outcome, requested_at, claim_expires_at
                )
                SELECT ?, bs.biller_id, ?, 'STATUS_CHECK', ?, 'PENDING', ?, ?
                FROM biller_services bs
                JOIN payments p ON p.service_id = bs.service_id
                WHERE p.payment_id = ?
                """,
                payment.paymentId(), attemptNumber, paymentReference, requestedAt,
                requestedAt.plus(STATUS_CHECK_CLAIM_LEASE), payment.paymentId());
        if (rows != 1) {
            throw new IllegalStateException(
                    "Unknown-payment status check attempt could not be claimed: " + paymentReference);
        }
        return Optional.of(new StatusRequeryClaim(
                payment.paymentId(), attemptNumber, payment.paymentReference(), payment.billerCode()));
    }

    public List<ConfirmedStatusCheck> findConfirmedStatusChecks() {
        return jdbcTemplate.query("""
                SELECT a.payment_id, a.attempt_number, p.payment_reference,
                       b.biller_code, a.attempt_outcome, a.biller_transaction_reference,
                       a.response_code, a.response_message
                FROM payment_attempts a
                JOIN payments p ON p.payment_id = a.payment_id
                JOIN biller_services bs ON bs.service_id = p.service_id
                JOIN billers b ON b.biller_id = bs.biller_id
                WHERE a.attempt_kind = 'STATUS_CHECK'
                  AND a.attempt_outcome IN ('RESPONSE_SUCCESS', 'RESPONSE_FAILED')
                ORDER BY a.payment_id, a.attempt_number
                """,
                (resultSet, rowNumber) -> new ConfirmedStatusCheck(
                        resultSet.getLong("payment_id"),
                        resultSet.getInt("attempt_number"),
                        resultSet.getString("payment_reference"),
                        resultSet.getString("biller_code"),
                        resultSet.getString("attempt_outcome").substring("RESPONSE_".length()),
                        resultSet.getString("biller_transaction_reference"),
                        resultSet.getString("response_code"),
                        resultSet.getString("response_message")));
    }

    @Transactional
    public void recordConfirmedStatusCheckResponse(
            StatusRequeryClaim claim,
            String outcome,
            String billerTransactionReference,
            String responseCode,
            String responseMessage,
            LocalDateTime respondedAt) {
        if (!"SUCCESS".equals(outcome) && !"FAILED".equals(outcome)) {
            throw new IllegalArgumentException("Only confirmed status responses can be staged");
        }
        int rows = jdbcTemplate.update("""
                UPDATE payment_attempts
                SET attempt_outcome = ?, biller_transaction_reference = ?,
                    response_code = ?, response_message = ?, responded_at = ?,
                    claim_expires_at = NULL
                WHERE payment_id = ? AND attempt_number = ? AND attempt_kind = 'STATUS_CHECK'
                  AND attempt_outcome = 'PENDING'
                """,
                "RESPONSE_" + outcome,
                billerTransactionReference,
                truncate(responseCode, 60),
                truncate(responseMessage, 500),
                respondedAt,
                claim.paymentId(),
                claim.attemptNumber());
        if (rows != 1) {
            throw new IllegalStateException(
                    "Confirmed status response could not be recorded: " + claim.paymentReference());
        }
    }

    @Transactional
    public void completeUnknownStatusCheck(
            StatusRequeryClaim claim,
            String outcome,
            String responseCode,
            String responseMessage,
            LocalDateTime respondedAt) {
        int rows = jdbcTemplate.update("""
                UPDATE payment_attempts
                SET attempt_outcome = ?, response_code = ?, response_message = ?,
                    responded_at = ?, claim_expires_at = NULL
                WHERE payment_id = ? AND attempt_number = ? AND attempt_kind = 'STATUS_CHECK'
                  AND attempt_outcome = 'PENDING'
                """,
                outcome,
                truncate(responseCode, 60),
                truncate(responseMessage, 500),
                respondedAt,
                claim.paymentId(),
                claim.attemptNumber());
        if (rows != 1) {
            throw new IllegalStateException(
                    "Unknown-payment status check attempt could not be completed: " + claim.paymentReference());
        }
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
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
        insertStatusHistory(paymentId, sequence, fromStatus, toStatus, source, reason, changedAt);
    }

    private void insertStatusHistory(
            long paymentId,
            int sequence,
            String fromStatus,
            String toStatus,
            String source,
            String reason,
            LocalDateTime changedAt) {
        jdbcTemplate.update("""
                INSERT INTO payment_status_history (
                    payment_id, sequence_number, from_status, to_status,
                    event_source, reason, changed_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, paymentId, sequence, fromStatus, toStatus, source, reason, changedAt);
    }

    private static Optional<PaymentRecord> singleOrEmpty(List<PaymentRecord> payments) {
        if (payments.size() > 1) {
            throw new IllegalStateException("Payment lookup returned more than one payment");
        }
        return payments.stream().findFirst();
    }

    private static void requireOneRow(int rows, String reference, String targetStatus) {
        if (rows != 1) {
            throw new IllegalStateException(
                    "Payment " + reference + " could not transition to " + targetStatus);
        }
    }

    public record PaymentCreation(
            long customerAccountId,
            Long agentAccountId,
            long serviceId,
            long feeRuleId,
            String paymentReference,
            String customerServiceReference,
            BigDecimal billAmount,
            BigDecimal feeAmount,
            BigDecimal totalAmount,
            BigDecimal commissionAmount) {
    }

    public record PaymentRecord(
            long paymentId,
            long customerAccountId,
            Long agentAccountId,
            long serviceId,
            long feeRuleId,
            String paymentReference,
            String customerServiceReference,
            BigDecimal billAmount,
            BigDecimal feeAmount,
            BigDecimal totalAmount,
            BigDecimal commissionAmount,
            String status,
            String failureReason,
            String billerCode,
            String serviceCode,
            String requestFingerprint) {
    }

    public record UnknownPaymentCandidate(
            long paymentId,
            String paymentReference,
            String billerCode,
            LocalDateTime unknownSince,
            int statusCheckCount,
            LocalDateTime lastRequestedAt,
            int pendingStatusCheckCount) {
    }

    public record ConfirmedStatusCheck(
            long paymentId,
            int attemptNumber,
            String paymentReference,
            String billerCode,
            String outcome,
            String billerTransactionReference,
            String responseCode,
            String responseMessage) {
    }

    public record StatusRequeryClaim(
            long paymentId,
            int attemptNumber,
            String paymentReference,
            String billerCode) {
    }

    private record PendingStatusCheck(
            long attemptId,
            int attemptNumber,
            LocalDateTime requestedAt,
            LocalDateTime claimExpiresAt) {
    }
}
