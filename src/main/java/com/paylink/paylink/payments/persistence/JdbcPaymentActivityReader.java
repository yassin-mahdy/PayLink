package com.paylink.paylink.payments.persistence;

import com.paylink.paylink.payments.api.PaymentActivityReader;
import com.paylink.paylink.payments.api.PaymentActivityReader.DailyPaymentQuery;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPaymentActivityReader implements PaymentActivityReader {

    private static final Set<String> PAYMENT_STATUSES = Set.of(
            "Initiated", "FundsHeld", "SentToBiller", "Completed",
            "Rejected", "Failed", "Unknown", "Refunded");

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentActivityReader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public BigDecimal dailyTotal(DailyPaymentQuery query) {
        if (!PAYMENT_STATUSES.containsAll(query.paymentStatuses())) {
            throw new IllegalArgumentException("Daily-limit payment statuses are unsupported");
        }
        String amountColumn = query.amountBasis() == AmountBasis.BILL_AMOUNT
                ? "bill_amount"
                : "total_amount";
        String timeColumn = query.timestampBasis() == TimestampBasis.CREATED_AT
                ? "created_at"
                : "completed_at";
        String placeholders = query.paymentStatuses().stream()
                .map(status -> "?")
                .collect(Collectors.joining(", "));
        List<Object> parameters = new ArrayList<>();
        parameters.add(query.customerAccountId());
        parameters.add(query.excludingPaymentReference());
        parameters.add(utcDateTime(query.startInclusive()));
        parameters.add(utcDateTime(query.endExclusive()));
        parameters.addAll(query.paymentStatuses());
        BigDecimal total = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(%s), 0)
                FROM payments
                WHERE customer_account_id = ?
                  AND payment_reference <> ?
                  AND %s >= ?
                  AND %s < ?
                  AND current_status IN (%s)
                """.formatted(amountColumn, timeColumn, timeColumn, placeholders),
                BigDecimal.class,
                parameters.toArray());
        return total == null ? BigDecimal.ZERO : total;
    }

    private static LocalDateTime utcDateTime(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
