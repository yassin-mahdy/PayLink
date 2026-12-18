package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.api.FraudPolicyUnresolvedException;
import com.paylink.paylink.fraud.persistence.FraudActivityStore;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.time.Instant;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(50)
public class VelocityLimitFraudCheck extends AbstractFraudCheckHandler {

    private static final java.time.Duration VELOCITY_WINDOW = java.time.Duration.ofSeconds(60);
    private static final int MAXIMUM_ATTEMPTS = 5;
    private static final java.time.Duration TEMPORARY_BLOCK_DURATION = java.time.Duration.ofMinutes(10);

    private final FraudLimitPolicy policy;
    private final FraudActivityStore activityStore;

    public VelocityLimitFraudCheck(FraudLimitPolicy policy, FraudActivityStore activityStore) {
        this.policy = policy;
        this.activityStore = activityStore;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckContext request) {
        FraudLimitPolicy.VelocityWindowPolicy velocityPolicy = policy.velocityWindowPolicy()
                .orElseThrow(() -> new FraudPolicyUnresolvedException(
                        "AMB-23: velocity-window and attempt-count semantics are unresolved"));
        Instant now = request.checkedAt();
        Instant windowStart = velocityPolicy.windowMode() == FraudLimitPolicy.WindowMode.ROLLING
                ? now.minus(VELOCITY_WINDOW)
                : fixedWindowStart(now, VELOCITY_WINDOW);
        Instant windowEnd = velocityPolicy.windowMode() == FraudLimitPolicy.WindowMode.ROLLING
                ? now
                : windowStart.plus(VELOCITY_WINDOW);
        activityStore.recordAttempt(
                request.customerAccountId(), request.paymentReference(), now);
        long attempts = activityStore.countAttempts(
                request.customerAccountId(),
                windowStart,
                windowEnd,
                velocityPolicy.includeWindowStart(),
                velocityPolicy.includeWindowEnd());
        if (attempts > MAXIMUM_ATTEMPTS) {
            Instant blockedUntil = now.plus(TEMPORARY_BLOCK_DURATION);
            activityStore.blockUntil(request.customerAccountId(), blockedUntil);
            return FraudCheckResult.rejected(
                    "VELOCITY_LIMIT",
                    "More than " + MAXIMUM_ATTEMPTS
                            + " payments were attempted within the configured velocity window");
        }
        return FraudCheckResult.pass();
    }

    private static Instant fixedWindowStart(Instant now, java.time.Duration window) {
        long windowMillis = window.toMillis();
        return Instant.ofEpochMilli(Math.floorDiv(now.toEpochMilli(), windowMillis) * windowMillis);
    }
}
