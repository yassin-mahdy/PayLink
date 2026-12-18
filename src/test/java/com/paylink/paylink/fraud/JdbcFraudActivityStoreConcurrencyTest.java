package com.paylink.paylink.fraud;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.persistence.FraudActivityStore;
import com.paylink.paylink.fraud.persistence.JdbcFraudActivityStore;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class JdbcFraudActivityStoreConcurrencyTest {

    @Test
    void concurrentAttemptsAreSerializedAndSixthTriggersTheVelocityBlock() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:fraud_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        createSchema(jdbcTemplate);
        FraudActivityStore store = new JdbcFraudActivityStore(jdbcTemplate);
        FraudLimitPolicy policy = velocityPolicy();
        VelocityLimitFraudCheck velocity = new VelocityLimitFraudCheck(policy, store);
        FraudCheckChain chain = new FraudCheckChain(List.of(velocity), policy);
        TransactionTemplate transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        Instant now = Instant.parse("2026-12-18T12:00:00Z");
        ExecutorService executor = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger rejected = new AtomicInteger();
        try {
            for (int index = 0; index < 6; index++) {
                String reference = "P-" + index;
                jdbcTemplate.update("INSERT INTO payments (payment_reference) VALUES (?)", reference);
            }
            Future<?>[] requests = new Future<?>[6];
            for (int index = 0; index < requests.length; index++) {
                int attemptNumber = index;
                requests[index] = executor.submit(() -> {
                    await(start);
                    FraudCheckResult result = transactions.execute(status -> {
                        store.lockCustomer(1L);
                        return chain.check(new FraudCheckContext(
                                1L, "ACTIVE", "basic", "P-" + attemptNumber,
                                new BigDecimal("10.00"), new BigDecimal("10.00"), now));
                    });
                    if (result != null && !result.approved()) {
                        rejected.incrementAndGet();
                    }
                });
            }
            start.countDown();
            for (Future<?> request : requests) {
                request.get(10, TimeUnit.SECONDS);
            }

            assertThat(rejected.get()).isEqualTo(1);
            assertThat(store.countAttempts(
                    1L, now.minusSeconds(60), now, true, true)).isEqualTo(6);
            assertThat(store.blockedUntil(1L)).contains(now.plus(Duration.ofMinutes(10)));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void createSchema(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("CREATE TABLE accounts (account_id BIGINT PRIMARY KEY)");
        jdbcTemplate.update("INSERT INTO accounts (account_id) VALUES (1)");
        jdbcTemplate.execute("""
                CREATE TABLE payments (
                    payment_reference VARCHAR(80) PRIMARY KEY,
                    customer_account_id BIGINT,
                    bill_amount DECIMAL(19,2),
                    total_amount DECIMAL(19,2),
                    current_status VARCHAR(16),
                    created_at TIMESTAMP,
                    completed_at TIMESTAMP
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE fraud_velocity_state (
                    customer_account_id BIGINT PRIMARY KEY,
                    blocked_until TIMESTAMP NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE fraud_velocity_attempts (
                    customer_account_id BIGINT NOT NULL,
                    payment_reference VARCHAR(80) PRIMARY KEY,
                    attempted_at TIMESTAMP NOT NULL
                )
                """);
    }

    private static FraudLimitPolicy velocityPolicy() {
        return new FraudLimitPolicy() {
            @Override public Optional<AmountBasis> singlePaymentAmountBasis() { return Optional.empty(); }
            @Override public Optional<AmountBasis> dailyLimitAmountBasis() { return Optional.empty(); }
            @Override public Optional<DailyLimitPolicy> dailyLimitPolicy() { return Optional.empty(); }
            @Override
            public Optional<VelocityWindowPolicy> velocityWindowPolicy() {
                return Optional.of(new VelocityWindowPolicy(
                        WindowMode.ROLLING,
                        true,
                        true,
                        AttemptScope.AFTER_OTHER_FRAUD_CHECKS));
            }
        };
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted before concurrent fraud request", exception);
        }
    }
}
