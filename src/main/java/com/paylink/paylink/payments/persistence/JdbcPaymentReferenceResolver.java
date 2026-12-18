package com.paylink.paylink.payments.persistence;

import com.paylink.paylink.wallet.api.PaymentReferenceResolver;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Resolves references against the persisted Payments table until Payments adds its JPA persistence
 * adapter. This implementation belongs to Payments; Wallet depends only on the API contract.
 */
@Repository
public class JdbcPaymentReferenceResolver implements PaymentReferenceResolver {

    private static final String FIND_PAYMENT_ID = """
            SELECT payment_id
            FROM payments
            WHERE payment_reference = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentReferenceResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<Long> resolvePaymentId(String paymentReference) {
        List<Long> paymentIds = jdbcTemplate.query(
                FIND_PAYMENT_ID,
                (resultSet, rowNumber) -> resultSet.getLong("payment_id"),
                paymentReference);
        if (paymentIds.size() > 1) {
            throw new IllegalStateException("Payment reference resolved to more than one payment");
        }
        return paymentIds.stream().findFirst();
    }
}
