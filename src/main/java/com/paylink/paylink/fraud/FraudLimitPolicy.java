package com.paylink.paylink.fraud;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;

public interface FraudLimitPolicy {

    Optional<AmountBasis> singlePaymentAmountBasis();

    Optional<AmountBasis> dailyLimitAmountBasis();

    Optional<DailyLimitPolicy> dailyLimitPolicy();

    Optional<VelocityWindowPolicy> velocityWindowPolicy();

    enum AmountBasis {
        BILL_AMOUNT,
        TOTAL_AMOUNT
    }

    record DailyLimitPolicy(
            ZoneId zoneId,
            Set<String> countedPaymentStatuses,
            PaymentTimeBasis paymentTimeBasis) {
        public DailyLimitPolicy {
            if (zoneId == null || countedPaymentStatuses == null || countedPaymentStatuses.isEmpty()
                    || paymentTimeBasis == null) {
                throw new IllegalArgumentException(
                        "Daily-limit zone, statuses, and payment time basis are required");
            }
            countedPaymentStatuses = Set.copyOf(countedPaymentStatuses);
        }
    }

    enum PaymentTimeBasis {
        CREATED_AT,
        COMPLETED_AT
    }

    record VelocityWindowPolicy(
            WindowMode windowMode,
            boolean includeWindowStart,
            boolean includeWindowEnd,
            AttemptScope attemptScope) {
        public VelocityWindowPolicy {
            if (windowMode == null || attemptScope == null) {
                throw new IllegalArgumentException("Velocity window mode and attempt scope are required");
            }
        }
    }

    enum WindowMode {
        ROLLING,
        FIXED
    }

    enum AttemptScope {
        AFTER_OTHER_FRAUD_CHECKS,
        BEFORE_SINGLE_AND_DAILY_LIMITS
    }
}
