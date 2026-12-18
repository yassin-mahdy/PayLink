package com.paylink.paylink.fees;

import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.api.FeeQuote;
import com.paylink.paylink.fees.api.FeeQuoteService;
import com.paylink.paylink.fees.api.FeeResult;
import com.paylink.paylink.fees.persistence.BillerServiceLookup;
import com.paylink.paylink.fees.persistence.BillerServiceReference;
import com.paylink.paylink.fees.persistence.FeeRule;
import com.paylink.paylink.fees.persistence.FeeRuleJpaRepository;
import com.paylink.paylink.fees.strategy.FeeCalculationStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeeServiceImpl implements FeeQuoteService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999999.99");
    private static final BigDecimal COMMISSION_RATE = new BigDecimal("0.40");
    private static final int BILLER_CODE_MAX_LENGTH = 40;
    private static final int SERVICE_CODE_MAX_LENGTH = 40;
    private static final String SERVICE_SCOPE = "SERVICE";
    private static final String PROMOTION_SCOPE = "BILLER_PROMOTION";

    private final BillerServiceLookup billerServiceLookup;
    private final FeeRuleJpaRepository feeRuleRepository;
    private final Map<String, FeeCalculationStrategy> strategies;
    private final Clock clock;

    public FeeServiceImpl(
            BillerServiceLookup billerServiceLookup,
            FeeRuleJpaRepository feeRuleRepository,
            List<FeeCalculationStrategy> strategies,
            Clock clock) {
        this.billerServiceLookup = billerServiceLookup;
        this.feeRuleRepository = feeRuleRepository;
        this.clock = clock;
        Map<String, FeeCalculationStrategy> strategiesByMethod = new HashMap<>();
        for (FeeCalculationStrategy strategy : strategies) {
            if (strategiesByMethod.putIfAbsent(strategy.calculationMethod(), strategy) != null) {
                throw new IllegalStateException(
                        "Multiple fee calculation strategies registered for " + strategy.calculationMethod());
            }
        }
        this.strategies = Map.copyOf(strategiesByMethod);
    }

    @Override
    @Transactional(readOnly = true)
    public FeeResult calculateFee(String billerCode, BigDecimal billAmount, Long agentId) {
        String normalizedBillerCode = validateBillerCode(billerCode);
        List<BillerServiceReference> services = billerServiceLookup.findActiveServices(normalizedBillerCode);
        if (services.isEmpty()) {
            throw feeError(FeeCalculationException.Reason.BILLER_NOT_FOUND,
                    "Biller has no active service: " + normalizedBillerCode);
        }
        if (services.size() > 1) {
            throw feeError(FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE,
                    "Biller has multiple active services but fee calculation identifies only the biller");
        }
        return calculateForService(normalizedBillerCode, services.get(0), billAmount, agentId).result();
    }

    @Override
    @Transactional(readOnly = true)
    public FeeResult calculateFee(
            String billerCode, String serviceCode, BigDecimal billAmount, Long agentId) {
        String normalizedBillerCode = validateBillerCode(billerCode);
        String normalizedServiceCode = validateServiceCode(serviceCode);
        List<BillerServiceReference> services =
                billerServiceLookup.findActiveServices(normalizedBillerCode, normalizedServiceCode);
        if (services.isEmpty()) {
            throw feeError(FeeCalculationException.Reason.SERVICE_NOT_FOUND,
                    "No active service " + normalizedServiceCode + " exists for biller: " + normalizedBillerCode);
        }
        if (services.size() > 1) {
            throw feeError(FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE,
                    "Multiple active services match " + normalizedServiceCode
                            + " for biller: " + normalizedBillerCode);
        }
        return calculateForService(normalizedBillerCode, services.get(0), billAmount, agentId).result();
    }

    @Override
    @Transactional(readOnly = true)
    public FeeQuote calculateFeeQuote(
            String billerCode, String serviceCode, BigDecimal billAmount, Long agentId) {
        String normalizedBillerCode = validateBillerCode(billerCode);
        String normalizedServiceCode = validateServiceCode(serviceCode);
        List<BillerServiceReference> services =
                billerServiceLookup.findActiveServices(normalizedBillerCode, normalizedServiceCode);
        if (services.isEmpty()) {
            throw feeError(FeeCalculationException.Reason.SERVICE_NOT_FOUND,
                    "No active service " + normalizedServiceCode + " exists for biller: " + normalizedBillerCode);
        }
        if (services.size() > 1) {
            throw feeError(FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE,
                    "Multiple active services match " + normalizedServiceCode
                            + " for biller: " + normalizedBillerCode);
        }
        return calculateForService(normalizedBillerCode, services.get(0), billAmount, agentId);
    }

    private FeeQuote calculateForService(
            String billerCode, BillerServiceReference service, BigDecimal billAmount, Long agentId) {
        BigDecimal normalizedBillAmount = validateBillAmount(billAmount);
        if (agentId != null && agentId <= 0) {
            throw feeError(FeeCalculationException.Reason.INVALID_AGENT_ID,
                    "Agent ID must be a positive account ID");
        }

        Long billerId = service.billerId();
        List<Long> serviceIds = List.of(service.serviceId());
        LocalDateTime now = LocalDateTime.now(clock);

        List<FeeRule> applicableServiceRules = feeRuleRepository
                .findByRuleScopeAndServiceIdInAndEnabledTrue(SERVICE_SCOPE, serviceIds)
                .stream()
                .filter(rule -> isValidAt(rule, now))
                .toList();
        if (applicableServiceRules.isEmpty()) {
            throw feeError(FeeCalculationException.Reason.FEE_RULE_NOT_FOUND,
                    "No enabled service fee rule applies to biller: " + billerCode);
        }
        if (applicableServiceRules.size() > 1) {
            throw feeError(FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE,
                    "More than one enabled service fee rule applies to biller: " + billerCode);
        }

        FeeRule serviceRule = applicableServiceRules.get(0);
        FeeCalculationStrategy strategy = strategies.get(serviceRule.getCalculationMethod());
        if (strategy == null) {
            throw feeError(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION,
                    "Unsupported fee calculation method: " + serviceRule.getCalculationMethod());
        }
        BigDecimal serviceFee = strategy.calculate(serviceRule, normalizedBillAmount);
        if (serviceFee.signum() < 0 || serviceFee.compareTo(MAX_AMOUNT) > 0) {
            throw feeError(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION,
                    "Calculated service fee is outside the DECIMAL(19,2) range");
        }

        List<FeeRule> promotions = feeRuleRepository
                .findByRuleScopeAndBillerIdAndEnabledTrue(PROMOTION_SCOPE, billerId);
        List<FeeRule> activePromotions = new ArrayList<>();
        for (FeeRule promotion : promotions) {
            validatePromotionPeriod(promotion);
            if (isValidAt(promotion, now)) {
                activePromotions.add(promotion);
            }
        }
        if (activePromotions.size() > 1) {
            throw feeError(FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE,
                    "More than one biller promotion is active");
        }
        Long appliedRuleId = serviceRule.getId();
        if (!activePromotions.isEmpty()) {
            serviceFee = BigDecimal.ZERO.setScale(2);
            appliedRuleId = activePromotions.get(0).getId();
        }

        // Commission is also rounded HALF_UP to the two-decimal monetary scale.
        BigDecimal commission = agentId == null
                ? BigDecimal.ZERO.setScale(2)
                : serviceFee.multiply(COMMISSION_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = normalizedBillAmount.add(serviceFee).setScale(2, RoundingMode.UNNECESSARY);
        if (total.compareTo(MAX_AMOUNT) > 0) {
            throw feeError(FeeCalculationException.Reason.FINAL_AMOUNT_OVERFLOW,
                    "Final customer amount exceeds the DECIMAL(19,2) limit");
        }
        return new FeeQuote(
                service.serviceId(),
                appliedRuleId,
                new FeeResult(serviceFee, commission, total));
    }

    private static String validateBillerCode(String billerCode) {
        if (billerCode == null || billerCode.isBlank()) {
            throw feeError(FeeCalculationException.Reason.INVALID_BILLER_CODE,
                    "Biller code is required");
        }
        String normalized = billerCode.trim();
        if (normalized.length() > BILLER_CODE_MAX_LENGTH) {
            throw feeError(FeeCalculationException.Reason.INVALID_BILLER_CODE,
                    "Biller code exceeds " + BILLER_CODE_MAX_LENGTH + " characters");
        }
        return normalized;
    }

    private static String validateServiceCode(String serviceCode) {
        if (serviceCode == null || serviceCode.isBlank()) {
            throw feeError(FeeCalculationException.Reason.INVALID_SERVICE_CODE,
                    "Service code is required");
        }
        String normalized = serviceCode.trim();
        if (normalized.length() > SERVICE_CODE_MAX_LENGTH) {
            throw feeError(FeeCalculationException.Reason.INVALID_SERVICE_CODE,
                    "Service code exceeds " + SERVICE_CODE_MAX_LENGTH + " characters");
        }
        return normalized;
    }

    private static BigDecimal validateBillAmount(BigDecimal billAmount) {
        if (billAmount == null || billAmount.signum() <= 0) {
            throw feeError(FeeCalculationException.Reason.INVALID_BILL_AMOUNT,
                    "Bill amount must be greater than zero");
        }
        try {
            BigDecimal normalized = billAmount.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.compareTo(MAX_AMOUNT) > 0) {
                throw feeError(FeeCalculationException.Reason.INVALID_BILL_AMOUNT,
                        "Bill amount exceeds the DECIMAL(19,2) limit");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw feeError(FeeCalculationException.Reason.INVALID_BILL_AMOUNT,
                    "Bill amount cannot have more than two fractional digits");
        }
    }

    private static boolean isValidAt(FeeRule rule, LocalDateTime now) {
        // DATETIME2 validity is interpreted in UTC; start is inclusive and end is exclusive.
        return (rule.getValidFrom() == null || !now.isBefore(rule.getValidFrom()))
                && (rule.getValidTo() == null || now.isBefore(rule.getValidTo()));
    }

    private static void validatePromotionPeriod(FeeRule rule) {
        if (rule.getValidFrom() == null || rule.getValidTo() == null
                || !rule.getValidTo().isAfter(rule.getValidFrom())) {
            throw feeError(FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION,
                    "Biller promotions require a valid start and end time");
        }
    }

    private static FeeCalculationException feeError(
            FeeCalculationException.Reason reason, String message) {
        return new FeeCalculationException(reason, message);
    }
}
