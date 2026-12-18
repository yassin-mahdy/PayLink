package com.paylink.paylink.payments.persistence;

import com.paylink.paylink.wallet.api.PaymentReferenceResolver;
import com.paylink.paylink.wallet.api.CompletedAgentPayment;
import com.paylink.paylink.wallet.api.CompletedAgentPaymentResolver;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Resolves references against the persisted Payments table until Payments adds its JPA persistence
 * adapter. This implementation belongs to Payments; Wallet depends only on the API contract.
 */
@Repository
public class JdbcPaymentReferenceResolver implements PaymentReferenceResolver, CompletedAgentPaymentResolver {

    private static final String FIND_PAYMENT_ID = """
            SELECT payment_id
            FROM payments
            WHERE payment_reference = ?
            """;

    private static final String FIND_COMPLETED_AGENT_PAYMENT = """
            SELECT payment_id, agent_account_id
            FROM payments
            WHERE payment_reference = ?
              AND current_status = 'Completed'
              AND agent_account_id IS NOT NULL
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

    @Override
    public Optional<CompletedAgentPayment> resolveCompletedAgentPayment(String paymentReference) {
        List<CompletedAgentPayment> payments = jdbcTemplate.query(
                FIND_COMPLETED_AGENT_PAYMENT,
                (resultSet, rowNumber) -> new CompletedAgentPayment(
                        resultSet.getLong("payment_id"),
                        resultSet.getLong("agent_account_id")),
                paymentReference);
        if (payments.size() > 1) {
            throw new IllegalStateException("Payment reference resolved to more than one completed payment");
        }
        return payments.stream().findFirst();
    }
}
