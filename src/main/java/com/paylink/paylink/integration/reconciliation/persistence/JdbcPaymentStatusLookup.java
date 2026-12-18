package com.paylink.paylink.integration.reconciliation.persistence;

import com.paylink.paylink.integration.reconciliation.PaymentStatus;
import com.paylink.paylink.integration.reconciliation.PaymentStatusLookup;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads a payment's status from the payments table for Reconciliation.
 * It only runs SELECT: Reconciliation can look at a payment but never change it. Payments owns the table.
 */
@Repository
public class JdbcPaymentStatusLookup implements PaymentStatusLookup {

    private static final String FIND_STATUS = """
            SELECT current_status
            FROM payments
            WHERE payment_reference = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentStatusLookup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<PaymentStatus> find(String paymentReference) {
        List<String> statuses = jdbcTemplate.query(
                FIND_STATUS,
                (resultSet, rowNumber) -> resultSet.getString("current_status"),
                paymentReference);
        return statuses.stream().findFirst().map(JdbcPaymentStatusLookup::toStatus);
    }

    /** The payments table keeps eight states. Reconciliation only tells four of them apart. */
    static PaymentStatus toStatus(String stored) {
        return switch (stored) {
            case "Completed" -> PaymentStatus.COMPLETED;
            case "Unknown" -> PaymentStatus.UNKNOWN;
            case "Failed" -> PaymentStatus.FAILED;
            case "Refunded" -> PaymentStatus.REFUNDED;
            default -> PaymentStatus.OTHER;
        };
    }
}
