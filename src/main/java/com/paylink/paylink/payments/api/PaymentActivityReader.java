package com.paylink.paylink.payments.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

public interface PaymentActivityReader {

    BigDecimal dailyTotal(DailyPaymentQuery query);

    record DailyPaymentQuery(
            long customerAccountId,
            String excludingPaymentReference,
            Instant startInclusive,
            Instant endExclusive,
            Set<String> paymentStatuses,
            AmountBasis amountBasis,
            TimestampBasis timestampBasis) {
        public DailyPaymentQuery {
            if (customerAccountId <= 0 || excludingPaymentReference == null
                    || startInclusive == null || endExclusive == null
                    || paymentStatuses == null || paymentStatuses.isEmpty()
                    || amountBasis == null || timestampBasis == null) {
                throw new IllegalArgumentException("Daily payment query fields are required");
            }
            paymentStatuses = Set.copyOf(paymentStatuses);
        }
    }

    enum AmountBasis {
        BILL_AMOUNT,
        TOTAL_AMOUNT
    }

    enum TimestampBasis {
        CREATED_AT,
        COMPLETED_AT
    }
}
