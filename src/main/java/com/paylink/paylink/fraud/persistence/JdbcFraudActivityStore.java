package com.paylink.paylink.fraud.persistence;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFraudActivityStore implements FraudActivityStore {

    private final JdbcTemplate jdbcTemplate;

    public JdbcFraudActivityStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void lockCustomer(long customerAccountId) {
        try {
            jdbcTemplate.update("""
                    INSERT INTO fraud_velocity_state (customer_account_id, blocked_until)
                    VALUES (?, NULL)
                    """, customerAccountId);
        } catch (DuplicateKeyException exception) {
            // The account's serialization row was created by a prior request.
        }
        int rows = jdbcTemplate.update("""
                UPDATE fraud_velocity_state
                SET blocked_until = blocked_until
                WHERE customer_account_id = ?
                """, customerAccountId);
        if (rows != 1) {
            throw new IllegalStateException(
                    "Could not acquire fraud-check lock for customer account " + customerAccountId);
        }
    }

    @Override
    public Optional<Instant> blockedUntil(long customerAccountId) {
        List<LocalDateTime> values = jdbcTemplate.query("""
                SELECT blocked_until
                FROM fraud_velocity_state
                WHERE customer_account_id = ?
                """,
                (resultSet, rowNumber) -> resultSet.getObject("blocked_until", LocalDateTime.class),
                customerAccountId);
        return values.stream()
                .filter(java.util.Objects::nonNull)
                .map(value -> value.toInstant(ZoneOffset.UTC))
                .findFirst();
    }

    @Override
    public void recordAttempt(long customerAccountId, String paymentReference, Instant attemptedAt) {
        jdbcTemplate.update("""
                INSERT INTO fraud_velocity_attempts (
                    customer_account_id, payment_reference, attempted_at
                )
                VALUES (?, ?, ?)
                """, customerAccountId, paymentReference, utcDateTime(attemptedAt));
    }

    @Override
    public long countAttempts(
            long customerAccountId,
            Instant start,
            Instant end,
            boolean includeStart,
            boolean includeEnd) {
        String startOperator = includeStart ? ">=" : ">";
        String endOperator = includeEnd ? "<=" : "<";
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM fraud_velocity_attempts
                WHERE customer_account_id = ?
                  AND attempted_at %s ?
                  AND attempted_at %s ?
                """.formatted(startOperator, endOperator), Long.class, customerAccountId,
                utcDateTime(start), utcDateTime(end));
        return count == null ? 0L : count;
    }

    @Override
    public void blockUntil(long customerAccountId, Instant blockedUntil) {
        int rows = jdbcTemplate.update("""
                UPDATE fraud_velocity_state
                SET blocked_until = ?
                WHERE customer_account_id = ?
                """, utcDateTime(blockedUntil), customerAccountId);
        if (rows != 1) {
            throw new IllegalStateException(
                    "Could not persist velocity block for customer account " + customerAccountId);
        }
    }

    private static LocalDateTime utcDateTime(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

}
