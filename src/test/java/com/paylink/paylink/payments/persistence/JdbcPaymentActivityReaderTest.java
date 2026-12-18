package com.paylink.paylink.payments.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.paylink.payments.api.PaymentActivityReader;
import com.paylink.paylink.payments.api.PaymentActivityReader.AmountBasis;
import com.paylink.paylink.payments.api.PaymentActivityReader.DailyPaymentQuery;
import com.paylink.paylink.payments.api.PaymentActivityReader.TimestampBasis;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcPaymentActivityReaderTest {

    @Test
    void readsDailyTotalsUsingConfiguredColumnsAndExcludesTheCurrentPayment() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:payment_activity_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE payments (
                    payment_reference VARCHAR(80) PRIMARY KEY,
                    customer_account_id BIGINT NOT NULL,
                    bill_amount DECIMAL(19,2) NOT NULL,
                    total_amount DECIMAL(19,2) NOT NULL,
                    current_status VARCHAR(16) NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    completed_at TIMESTAMP NULL
                )
                """);
        jdbcTemplate.update("""
                INSERT INTO payments (
                    payment_reference, customer_account_id, bill_amount, total_amount,
                    current_status, created_at, completed_at
                )
                VALUES ('P-PAID', 10, 100, 105, 'Completed', ?, ?)
                """,
                LocalDateTime.parse("2026-12-18T10:00:00"),
                LocalDateTime.parse("2026-12-18T10:05:00"));
        jdbcTemplate.update("""
                INSERT INTO payments (
                    payment_reference, customer_account_id, bill_amount, total_amount,
                    current_status, created_at, completed_at
                )
                VALUES ('P-CURRENT', 10, 20, 25, 'Completed', ?, ?)
                """,
                LocalDateTime.parse("2026-12-18T10:06:00"),
                LocalDateTime.parse("2026-12-18T10:07:00"));
        PaymentActivityReader reader = new JdbcPaymentActivityReader(jdbcTemplate);

        var total = reader.dailyTotal(new DailyPaymentQuery(
                10L,
                "P-CURRENT",
                Instant.parse("2026-12-18T10:00:00Z"),
                Instant.parse("2026-12-19T00:00:00Z"),
                Set.of("Completed"),
                AmountBasis.TOTAL_AMOUNT,
                TimestampBasis.COMPLETED_AT));

        assertThat(total).isEqualByComparingTo("105.00");
    }
}
