package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.persistence.FraudActivityStore;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.time.Instant;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(20)
public class TemporaryVelocityBlockFraudCheck extends AbstractFraudCheckHandler {

    private final FraudActivityStore activityStore;

    public TemporaryVelocityBlockFraudCheck(FraudActivityStore activityStore) {
        this.activityStore = activityStore;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckContext request) {
        Optional<Instant> blockedUntil = activityStore.blockedUntil(request.customerAccountId());
        if (blockedUntil.isPresent() && request.checkedAt().isBefore(blockedUntil.get())) {
            return FraudCheckResult.rejected(
                    "TEMPORARY_VELOCITY_BLOCK",
                    "Payments are temporarily blocked until " + blockedUntil.get());
        }
        return FraudCheckResult.pass();
    }
}
