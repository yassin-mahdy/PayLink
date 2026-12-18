package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
public class FraudCheckChain {

    private final FraudCheckHandler first;

    public FraudCheckChain(List<FraudCheckHandler> handlers, FraudLimitPolicy policy) {
        if (handlers.isEmpty()) {
            throw new IllegalStateException("At least one fraud check handler is required");
        }
        List<FraudCheckHandler> orderedHandlers = handlers.stream()
                .sorted((left, right) -> Integer.compare(orderOf(left, policy), orderOf(right, policy)))
                .toList();
        first = orderedHandlers.get(0);
        for (int index = 1; index < orderedHandlers.size(); index++) {
            orderedHandlers.get(index - 1).linkWith(orderedHandlers.get(index));
        }
    }

    public FraudCheckResult check(FraudCheckContext request) {
        return first.handle(request);
    }

    private static int orderOf(FraudCheckHandler handler, FraudLimitPolicy policy) {
        if (handler instanceof VelocityLimitFraudCheck
                && policy.velocityWindowPolicy()
                        .map(value -> value.attemptScope()
                                == FraudLimitPolicy.AttemptScope.BEFORE_SINGLE_AND_DAILY_LIMITS)
                        .orElse(false)) {
            return 25;
        }
        Order order = handler.getClass().getAnnotation(Order.class);
        return order == null ? 0 : order.value();
    }
}
