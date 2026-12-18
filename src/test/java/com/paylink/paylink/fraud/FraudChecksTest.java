package com.paylink.paylink.fraud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.api.FraudPolicyUnresolvedException;
import com.paylink.paylink.fraud.persistence.FraudActivityStore;
import com.paylink.paylink.payments.api.FraudCheckContext;
import com.paylink.paylink.payments.api.PaymentActivityReader;
import com.paylink.paylink.payments.api.PaymentActivityReader.DailyPaymentQuery;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FraudChecksTest {

    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
    private static final long CUSTOMER_ID = 10L;

    @Test
    void blockedAccountIsRejectedByFirstChainHandler() {
        FakeFraudStore store = new FakeFraudStore();
        FraudLimitPolicy unresolvedPolicy = policy(Optional.empty(), Optional.empty(), Optional.empty());
        FraudCheckChain chain = new FraudCheckChain(List.of(
                new BlockedAccountFraudCheck(),
                new SinglePaymentLimitFraudCheck(unresolvedPolicy)), unresolvedPolicy);

        FraudCheckResult result = chain.check(request("BLOCKED", "basic", "100.00", "100.00", "P-1"));

        assertThat(result.approved()).isFalse();
        assertThat(result.reasonCode()).isEqualTo("ACCOUNT_BLOCKED");
        assertThat(store.attempts).isEmpty();
    }

    @Test
    void singlePaymentLimitIncludesBothBoundaryAmounts() {
        FraudLimitPolicy policy = policy(
                Optional.of(FraudLimitPolicy.AmountBasis.BILL_AMOUNT),
                Optional.empty(),
                Optional.empty());
        SinglePaymentLimitFraudCheck check = new SinglePaymentLimitFraudCheck(policy);

        assertThat(check.handle(request("ACTIVE", "basic", "5.00", "7.00", "P-5")).approved()).isTrue();
        assertThat(check.handle(request("ACTIVE", "basic", "10000.00", "10002.00", "P-10k")).approved())
                .isTrue();
        assertThat(check.handle(request("ACTIVE", "basic", "4.99", "6.99", "P-low")).reasonCode())
                .isEqualTo("SINGLE_PAYMENT_LIMIT");
        assertThat(check.handle(request("ACTIVE", "basic", "10000.01", "10002.01", "P-high")).reasonCode())
                .isEqualTo("SINGLE_PAYMENT_LIMIT");
    }

    @Test
    void singlePaymentLimitUsesConfiguredAmountBasis() {
        FraudLimitPolicy policy = policy(
                Optional.of(FraudLimitPolicy.AmountBasis.TOTAL_AMOUNT),
                Optional.empty(),
                Optional.empty());
        SinglePaymentLimitFraudCheck check = new SinglePaymentLimitFraudCheck(policy);

        assertThat(check.handle(request("ACTIVE", "basic", "4.00", "5.00", "P-total-low")).approved())
                .isTrue();
        assertThat(check.handle(request("ACTIVE", "basic", "9999.00", "10000.00", "P-total-high")).approved())
                .isTrue();
        assertThat(check.handle(request("ACTIVE", "basic", "4.00", "4.99", "P-total-under")).reasonCode())
                .isEqualTo("SINGLE_PAYMENT_LIMIT");
    }

    @Test
    void dailyLimitUsesVerificationLevelAndAllowsExactLimit() {
        FakePaymentActivityReader activityReader = new FakePaymentActivityReader();
        activityReader.dailyTotal = new BigDecimal("4900.00");
        FraudLimitPolicy policy = policy(
                Optional.of(FraudLimitPolicy.AmountBasis.BILL_AMOUNT),
                Optional.of(new FraudLimitPolicy.DailyLimitPolicy(
                        ZoneId.of("Africa/Cairo"),
                        Set.of("Completed", "FundsHeld", "SentToBiller", "Unknown"),
                        FraudLimitPolicy.PaymentTimeBasis.CREATED_AT)),
                Optional.empty());
        DailyTransactionLimitFraudCheck check = new DailyTransactionLimitFraudCheck(policy, activityReader);

        FraudCheckResult basicAtLimit = check.handle(
                request("ACTIVE", "basic", "100.00", "102.50", "P-basic"));
        FraudCheckResult basicOverLimit = check.handle(
                request("ACTIVE", "basic", "100.01", "102.51", "P-basic-over"));
        activityReader.dailyTotal = new BigDecimal("29000.00");
        FraudCheckResult verifiedAtLimit = check.handle(
                request("ACTIVE", "verified", "1000.00", "1020.00", "P-verified"));
        FraudCheckResult verifiedOverLimit = check.handle(
                request("ACTIVE", "verified", "1000.01", "1020.01", "P-verified-over"));

        assertThat(basicAtLimit.approved()).isTrue();
        assertThat(basicOverLimit.reasonCode()).isEqualTo("DAILY_TRANSACTION_LIMIT");
        assertThat(verifiedAtLimit.approved()).isTrue();
        assertThat(verifiedOverLimit.reasonCode()).isEqualTo("DAILY_TRANSACTION_LIMIT");
        assertThat(activityReader.lastQuery.startInclusive()).isEqualTo(
                NOW.atZone(ZoneId.of("Africa/Cairo")).toLocalDate()
                        .atStartOfDay(ZoneId.of("Africa/Cairo")).toInstant());
    }

    @Test
    void velocityWindowBoundaryAndTemporaryBlockExpiryAreEnforced() {
        FakeFraudStore store = new FakeFraudStore();
        store.attempts.addAll(List.of(
                NOW.minusSeconds(60),
                NOW.minusSeconds(40),
                NOW.minusSeconds(30),
                NOW.minusSeconds(20),
                NOW.minusSeconds(10)));
        FraudLimitPolicy policy = policy(
                Optional.empty(),
                Optional.empty(),
                Optional.of(new FraudLimitPolicy.VelocityWindowPolicy(
                        FraudLimitPolicy.WindowMode.ROLLING,
                        true,
                        true,
                        FraudLimitPolicy.AttemptScope.AFTER_OTHER_FRAUD_CHECKS)));
        VelocityLimitFraudCheck velocity = new VelocityLimitFraudCheck(policy, store);
        TemporaryVelocityBlockFraudCheck temporaryBlock = new TemporaryVelocityBlockFraudCheck(store);

        FraudCheckResult sixthAttempt = velocity.handle(
                request("ACTIVE", "basic", "10.00", "10.00", "P-six"));

        assertThat(sixthAttempt.reasonCode()).isEqualTo("VELOCITY_LIMIT");
        assertThat(store.blockedUntil).contains(NOW.plus(Duration.ofMinutes(10)));
        assertThat(temporaryBlock.handle(requestAt(NOW.plus(Duration.ofMinutes(9).plusSeconds(59))))
                .reasonCode()).isEqualTo("TEMPORARY_VELOCITY_BLOCK");
        assertThat(temporaryBlock.handle(requestAt(NOW.plus(Duration.ofMinutes(10)))).approved()).isTrue();

        FakeFraudStore outsideBoundaryStore = new FakeFraudStore();
        outsideBoundaryStore.attempts.addAll(List.of(
                NOW.minusSeconds(60).minusNanos(1),
                NOW.minusSeconds(40),
                NOW.minusSeconds(30),
                NOW.minusSeconds(20),
                NOW.minusSeconds(10)));
        VelocityLimitFraudCheck outsideBoundaryCheck =
                new VelocityLimitFraudCheck(policy, outsideBoundaryStore);
        assertThat(outsideBoundaryCheck.handle(
                request("ACTIVE", "basic", "10.00", "10.00", "P-outside")).approved()).isTrue();
        assertThat(outsideBoundaryStore.blockedUntil).isEmpty();
    }

    @Test
    void velocityAttemptScopeControlsWhetherEarlierLimitRejectionsAreCounted() {
        FakeFraudStore earlyStore = new FakeFraudStore();
        FraudLimitPolicy earlyPolicy = policy(
                Optional.empty(),
                Optional.empty(),
                Optional.of(new FraudLimitPolicy.VelocityWindowPolicy(
                        FraudLimitPolicy.WindowMode.ROLLING,
                        true,
                        true,
                        FraudLimitPolicy.AttemptScope.BEFORE_SINGLE_AND_DAILY_LIMITS)));
        FraudCheckChain earlyVelocity = new FraudCheckChain(List.of(
                new BlockedAccountFraudCheck(),
                new TemporaryVelocityBlockFraudCheck(earlyStore),
                new VelocityLimitFraudCheck(earlyPolicy, earlyStore),
                new SinglePaymentLimitFraudCheck(earlyPolicy)), earlyPolicy);

        assertThatThrownBy(() ->
                earlyVelocity.check(request("ACTIVE", "basic", "100.00", "100.00", "P-early")))
                .isInstanceOf(FraudPolicyUnresolvedException.class);
        assertThat(earlyStore.attempts).hasSize(1);

        FakeFraudStore lateStore = new FakeFraudStore();
        FraudLimitPolicy latePolicy = policy(
                Optional.empty(),
                Optional.empty(),
                Optional.of(new FraudLimitPolicy.VelocityWindowPolicy(
                        FraudLimitPolicy.WindowMode.ROLLING,
                        true,
                        true,
                        FraudLimitPolicy.AttemptScope.AFTER_OTHER_FRAUD_CHECKS)));
        FraudCheckChain lateVelocity = new FraudCheckChain(List.of(
                new BlockedAccountFraudCheck(),
                new TemporaryVelocityBlockFraudCheck(lateStore),
                new VelocityLimitFraudCheck(latePolicy, lateStore),
                new SinglePaymentLimitFraudCheck(latePolicy)), latePolicy);

        assertThatThrownBy(() ->
                lateVelocity.check(request("ACTIVE", "basic", "100.00", "100.00", "P-late")))
                .isInstanceOf(FraudPolicyUnresolvedException.class);
        assertThat(lateStore.attempts).isEmpty();
    }

    @Test
    void unresolvedPoliciesFailExplicitlyInsteadOfChoosingDefaults() {
        SinglePaymentLimitFraudCheck check = new SinglePaymentLimitFraudCheck(
                policy(Optional.empty(), Optional.empty(), Optional.empty()));

        assertThatThrownBy(() ->
                check.handle(request("ACTIVE", "basic", "100.00", "102.50", "P-unconfigured")))
                .isInstanceOf(FraudPolicyUnresolvedException.class)
                .hasMessageContaining("AMB-10");
    }

    private static FraudCheckContext request(
            String accountStatus,
            String verificationLevel,
            String billAmount,
            String totalAmount,
            String reference) {
        return new FraudCheckContext(
                CUSTOMER_ID,
                accountStatus,
                verificationLevel,
                reference,
                new BigDecimal(billAmount),
                new BigDecimal(totalAmount),
                NOW);
    }

    private static FraudCheckContext requestAt(Instant checkedAt) {
        return new FraudCheckContext(
                CUSTOMER_ID, "ACTIVE", "basic", "P-TIME",
                new BigDecimal("5.00"), new BigDecimal("5.00"), checkedAt);
    }

    private static FraudLimitPolicy policy(
            Optional<FraudLimitPolicy.AmountBasis> amountBasis,
            Optional<FraudLimitPolicy.DailyLimitPolicy> dailyPolicy,
            Optional<FraudLimitPolicy.VelocityWindowPolicy> velocityPolicy) {
        return new FraudLimitPolicy() {
            @Override
            public Optional<AmountBasis> singlePaymentAmountBasis() {
                return amountBasis;
            }

            @Override
            public Optional<AmountBasis> dailyLimitAmountBasis() {
                return amountBasis;
            }

            @Override
            public Optional<DailyLimitPolicy> dailyLimitPolicy() {
                return dailyPolicy;
            }

            @Override
            public Optional<VelocityWindowPolicy> velocityWindowPolicy() {
                return velocityPolicy;
            }
        };
    }

    private static final class FakeFraudStore implements FraudActivityStore {
        private final List<Instant> attempts = new ArrayList<>();
        private Optional<Instant> blockedUntil = Optional.empty();

        @Override public void lockCustomer(long customerAccountId) { }

        @Override
        public Optional<Instant> blockedUntil(long customerAccountId) {
            return blockedUntil;
        }

        @Override
        public void recordAttempt(long customerAccountId, String paymentReference, Instant attemptedAt) {
            attempts.add(attemptedAt);
        }

        @Override
        public long countAttempts(
                long customerAccountId,
                Instant start,
                Instant end,
                boolean includeStart,
                boolean includeEnd) {
            return attempts.stream().filter(attempt -> {
                boolean afterStart = includeStart ? !attempt.isBefore(start) : attempt.isAfter(start);
                boolean beforeEnd = includeEnd ? !attempt.isAfter(end) : attempt.isBefore(end);
                return afterStart && beforeEnd;
            }).count();
        }

        @Override
        public void blockUntil(long customerAccountId, Instant value) {
            blockedUntil = Optional.of(value);
        }
    }

    private static final class FakePaymentActivityReader implements PaymentActivityReader {
        private BigDecimal dailyTotal = BigDecimal.ZERO;
        private DailyPaymentQuery lastQuery;

        @Override
        public BigDecimal dailyTotal(DailyPaymentQuery query) {
            lastQuery = query;
            return dailyTotal;
        }
    }
}
