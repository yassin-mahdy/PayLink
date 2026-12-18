package com.paylink.paylink.fraud;

import com.paylink.paylink.fraud.api.FraudCheckResult;
import com.paylink.paylink.fraud.api.FraudPolicyUnresolvedException;
import com.paylink.paylink.payments.api.PaymentActivityReader;
import com.paylink.paylink.payments.api.PaymentActivityReader.AmountBasis;
import com.paylink.paylink.payments.api.PaymentActivityReader.DailyPaymentQuery;
import com.paylink.paylink.payments.api.PaymentActivityReader.TimestampBasis;
import com.paylink.paylink.payments.api.FraudCheckContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(40)
public class DailyTransactionLimitFraudCheck extends AbstractFraudCheckHandler {

    private static final BigDecimal BASIC_LIMIT = new BigDecimal("5000.00");
    private static final BigDecimal VERIFIED_LIMIT = new BigDecimal("30000.00");

    private final FraudLimitPolicy policy;
    private final PaymentActivityReader paymentActivityReader;

    public DailyTransactionLimitFraudCheck(
            FraudLimitPolicy policy, PaymentActivityReader paymentActivityReader) {
        this.policy = policy;
        this.paymentActivityReader = paymentActivityReader;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckContext request) {
        FraudLimitPolicy.AmountBasis basis = policy.dailyLimitAmountBasis()
                .orElseThrow(() -> new FraudPolicyUnresolvedException(
                        "AMB-10: the amount basis for daily limits is unresolved"));
        FraudLimitPolicy.DailyLimitPolicy dailyPolicy = policy.dailyLimitPolicy()
                .orElseThrow(() -> new FraudPolicyUnresolvedException(
                        "AMB-32: the daily boundary and time zone are unresolved"));
        BigDecimal limit = dailyLimit(request.verificationLevel());
        BigDecimal amount = basis == FraudLimitPolicy.AmountBasis.BILL_AMOUNT
                ? request.billAmount()
                : request.totalAmount();

        LocalDate paymentDate = request.checkedAt().atZone(dailyPolicy.zoneId()).toLocalDate();
        LocalDate nextDate = paymentDate.plusDays(1);
        BigDecimal alreadyPaid = paymentActivityReader.dailyTotal(new DailyPaymentQuery(
                request.customerAccountId(),
                request.paymentReference(),
                paymentDate.atStartOfDay(dailyPolicy.zoneId()).toInstant(),
                nextDate.atStartOfDay(dailyPolicy.zoneId()).toInstant(),
                dailyPolicy.countedPaymentStatuses(),
                basis == FraudLimitPolicy.AmountBasis.BILL_AMOUNT
                        ? AmountBasis.BILL_AMOUNT
                        : AmountBasis.TOTAL_AMOUNT,
                dailyPolicy.paymentTimeBasis() == FraudLimitPolicy.PaymentTimeBasis.CREATED_AT
                        ? TimestampBasis.CREATED_AT
                        : TimestampBasis.COMPLETED_AT));
        if (alreadyPaid.add(amount).compareTo(limit) > 0) {
            return FraudCheckResult.rejected(
                    "DAILY_TRANSACTION_LIMIT",
                    "Payment would exceed the daily limit of " + limit.toPlainString() + " EGP");
        }
        return FraudCheckResult.pass();
    }

    private static BigDecimal dailyLimit(String verificationLevel) {
        if ("BASIC".equalsIgnoreCase(verificationLevel)) {
            return BASIC_LIMIT;
        }
        if ("VERIFIED".equalsIgnoreCase(verificationLevel)) {
            return VERIFIED_LIMIT;
        }
        throw new FraudPolicyUnresolvedException(
                "Daily payment limit is not defined for verification level: " + verificationLevel);
    }
}
