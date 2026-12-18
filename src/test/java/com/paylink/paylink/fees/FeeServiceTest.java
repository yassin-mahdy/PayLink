package com.paylink.paylink.fees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.paylink.fees.api.FeeQuote;
import com.paylink.paylink.fees.api.FeeQuoteService;
import com.paylink.paylink.fees.api.FeeCalculationException;
import com.paylink.paylink.fees.api.FeeResult;
import com.paylink.paylink.fees.api.FeeService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:paylink_fees;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@Transactional
class FeeServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 12, 0);

    @Autowired
    private FeeService feeService;

    @Autowired
    private FeeQuoteService feeQuoteService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void electricityUsesItsConfiguredFixedFee() {
        BillerFixture biller = createBiller("ELECTRICITY");
        addFixedRule(biller, new BigDecimal("2.50"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("350.00"), null);

        assertAmounts(result, "2.50", "0.00", "352.50");
    }

    @Test
    void waterUsesItsConfiguredFixedFee() {
        BillerFixture biller = createBiller("WATER");
        addFixedRule(biller, new BigDecimal("2.50"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("100.00"), null);

        assertAmounts(result, "2.50", "0.00", "102.50");
    }

    @Test
    void percentageRuleCalculatesOnePointFivePercent() {
        BillerFixture biller = createBiller("MOBILE_TOP_UP");
        addPercentageRule(biller, new BigDecimal("1.5000"), new BigDecimal("1.00"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("200.00"), 10L);

        assertAmounts(result, "3.00", "1.20", "203.00");
    }

    @Test
    void percentageRuleAppliesItsMinimumFee() {
        BillerFixture biller = createBiller("MOBILE_TOP_UP");
        addPercentageRule(biller, new BigDecimal("1.5000"), new BigDecimal("1.00"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("10.00"), null);

        assertAmounts(result, "1.00", "0.00", "11.00");
    }

    @Test
    void tieredRuleUsesTheLowerTierAtExactlyTwoHundred() {
        BillerFixture biller = createBiller("INTERNET");
        addTieredRule(biller, new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"));

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("200.00"), null);

        assertAmounts(result, "2.00", "0.00", "202.00");
    }

    @Test
    void tieredRuleUsesTheUpperTierAboveTwoHundred() {
        BillerFixture biller = createBiller("INTERNET");
        addTieredRule(biller, new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"));

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("200.01"), null);

        assertAmounts(result, "4.00", "0.00", "204.01");
    }

    @Test
    void explicitServiceCodeSelectsTheMatchingRuleWhenBillerHasSeveralServices() {
        BillerFixture biller = createBiller();
        BillerFixture mobile = addService(biller, "MOBILE", "MOBILE_TOP_UP");
        BillerFixture internet = addService(biller, "INTERNET", "INTERNET");
        addPercentageRule(mobile, new BigDecimal("1.5000"), new BigDecimal("1.00"), true);
        addTieredRule(internet, new BigDecimal("200.00"),
                new BigDecimal("2.00"), new BigDecimal("4.00"));

        assertAmounts(
                feeService.calculateFee(biller.code(), "MOBILE", new BigDecimal("10.00"), null),
                "1.00", "0.00", "11.00");
        assertAmounts(
                feeService.calculateFee(biller.code(), "INTERNET", new BigDecimal("200.00"), null),
                "2.00", "0.00", "202.00");
        assertAmounts(
                feeService.calculateFee(biller.code(), "INTERNET", new BigDecimal("200.01"), null),
                "4.00", "0.00", "204.01");
    }

    @Test
    void activePromotionSetsFeeAndCommissionToZero() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        addPromotion(biller, NOW.minusDays(1), NOW.plusDays(1));

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("50.00"), 12L);

        assertAmounts(result, "0.00", "0.00", "50.00");
    }

    @Test
    void promotionStartIsInclusiveAndEndIsExclusive() {
        BillerFixture startsNow = createBiller();
        addFixedRule(startsNow, new BigDecimal("2.50"), true);
        addPromotion(startsNow, NOW, NOW.plusDays(1));
        BillerFixture endsNow = createBiller();
        addFixedRule(endsNow, new BigDecimal("2.50"), true);
        addPromotion(endsNow, NOW.minusDays(1), NOW);

        assertThat(feeService.calculateFee(startsNow.code(), BigDecimal.TEN, null).serviceFee())
                .isEqualByComparingTo("0.00");
        assertThat(feeService.calculateFee(endsNow.code(), BigDecimal.TEN, null).serviceFee())
                .isEqualByComparingTo("2.50");
    }

    @Test
    void expiredPromotionDoesNotApply() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        addPromotion(biller, NOW.minusDays(2), NOW.minusSeconds(1));

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("50.00"), null);

        assertAmounts(result, "2.50", "0.00", "52.50");
    }

    @Test
    void promotionForAnotherBillerDoesNotApply() {
        BillerFixture biller = createBiller();
        BillerFixture otherBiller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        addPromotion(otherBiller, NOW.minusDays(1), NOW.plusDays(1));

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("50.00"), null);

        assertAmounts(result, "2.50", "0.00", "52.50");
    }

    @Test
    void agentCommissionIsFortyPercentOfTheCalculatedFee() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("10.00"), 20L);

        assertThat(result.serviceFee()).isEqualByComparingTo("2.50");
        assertThat(result.agentCommission()).isEqualByComparingTo("1.00");
    }

    @Test
    void zeroServiceFeeProducesZeroAgentCommission() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, BigDecimal.ZERO, true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("10.00"), 20L);

        assertThat(result.agentCommission()).isEqualByComparingTo("0.00");
    }

    @Test
    void finalCustomerAmountAddsTheServiceFeeToTheBill() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);

        FeeResult result = feeService.calculateFee(biller.code(), new BigDecimal("100.00"), null);

        assertThat(result.finalCustomerAmount()).isEqualByComparingTo("102.50");
    }

    @Test
    void quoteReturnsTheServiceAndFeeRuleUsedByTheCalculation() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        Long ruleId = jdbcTemplate.queryForObject(
                "SELECT fee_rule_id FROM fee_rules WHERE service_id = ? AND rule_scope = 'SERVICE'",
                Long.class,
                biller.serviceId());

        FeeQuote quote = feeQuoteService.calculateFeeQuote(
                biller.code(), "DEFAULT", new BigDecimal("100.00"), null);

        assertThat(quote.serviceId()).isEqualTo(biller.serviceId());
        assertThat(quote.feeRuleId()).isEqualTo(ruleId);
        assertThat(quote.result().serviceFee()).isEqualByComparingTo("2.50");
    }

    @Test
    void quoteIdentifiesThePromotionRuleWhenPromotionOverridesTheServiceFee() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        addPromotion(biller, NOW.minusDays(1), NOW.plusDays(1));
        Long promotionId = jdbcTemplate.queryForObject(
                "SELECT fee_rule_id FROM fee_rules WHERE biller_id = ? AND rule_scope = 'BILLER_PROMOTION'",
                Long.class,
                biller.billerId());

        FeeQuote quote = feeQuoteService.calculateFeeQuote(
                biller.code(), "DEFAULT", new BigDecimal("100.00"), null);

        assertThat(quote.feeRuleId()).isEqualTo(promotionId);
        assertThat(quote.result().serviceFee()).isEqualByComparingTo("0.00");
    }

    @Test
    void missingAndDisabledFeeRulesAreRejected() {
        BillerFixture missingRule = createBiller();
        BillerFixture disabledRule = createBiller();
        addFixedRule(disabledRule, new BigDecimal("2.50"), false);

        assertFeeFailure(missingRule.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.FEE_RULE_NOT_FOUND);
        assertFeeFailure(disabledRule.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.FEE_RULE_NOT_FOUND);
        assertFeeFailure(missingRule.code(), "NOT_CONFIGURED", BigDecimal.TEN, null,
                FeeCalculationException.Reason.SERVICE_NOT_FOUND);
    }

    @Test
    void serviceFeeRulesOutsideTheirValidityPeriodAreRejected() {
        BillerFixture futureRule = createBiller();
        insertRule(futureRule.serviceId(), null, "SERVICE", "FIXED",
                new BigDecimal("2.50"), null, null, null, null, null, true, NOW.plusSeconds(1), null);
        BillerFixture expiredRule = createBiller();
        insertRule(expiredRule.serviceId(), null, "SERVICE", "FIXED",
                new BigDecimal("2.50"), null, null, null, null, null, true,
                null, NOW.minusSeconds(1));

        assertFeeFailure(futureRule.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.FEE_RULE_NOT_FOUND);
        assertFeeFailure(expiredRule.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.FEE_RULE_NOT_FOUND);
    }

    @Test
    void overlappingActivePromotionsAreRejectedAsAmbiguous() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);
        addPromotion(biller, NOW.minusDays(1), NOW.plusDays(1));
        addPromotion(biller, NOW.minusHours(1), NOW.plusHours(1));

        assertFeeFailure(biller.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE);
    }

    @Test
    void invalidAndAmbiguousFeeRulesAreRejected() {
        BillerFixture invalidRule = createBiller();
        insertRule(invalidRule.serviceId(), null, "SERVICE", "FIXED",
                null, null, null, null, null, null, true, null, null);
        BillerFixture ambiguousRules = createBiller();
        addFixedRule(ambiguousRules, new BigDecimal("2.50"), true);
        addFixedRule(ambiguousRules, new BigDecimal("3.00"), true);
        BillerFixture multipleServices = createBiller();
        addFixedRule(multipleServices, new BigDecimal("2.50"), true);
        jdbcTemplate.update("""
                INSERT INTO biller_services
                    (biller_id, service_code, service_type, minimum_amount, maximum_amount, is_active)
                VALUES (?, 'SECOND', 'BILL_PAYMENT', 0.00, 99999999999999999.99, 1)
                """, multipleServices.billerId());

        assertFeeFailure(invalidRule.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.INVALID_FEE_CONFIGURATION);
        assertFeeFailure(ambiguousRules.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE);
        assertFeeFailure(multipleServices.code(), BigDecimal.TEN, null,
                FeeCalculationException.Reason.AMBIGUOUS_FEE_RULE);
    }

    @Test
    void invalidBillerAmountsAndAgentIdsAreRejected() {
        BillerFixture biller = createBiller();
        addFixedRule(biller, new BigDecimal("2.50"), true);

        assertFeeFailure(null, BigDecimal.TEN, null, FeeCalculationException.Reason.INVALID_BILLER_CODE);
        assertFeeFailure(" ", BigDecimal.TEN, null, FeeCalculationException.Reason.INVALID_BILLER_CODE);
        assertFeeFailure("X".repeat(41), BigDecimal.TEN, null,
                FeeCalculationException.Reason.INVALID_BILLER_CODE);
        assertFeeFailure(biller.code(), null, null, FeeCalculationException.Reason.INVALID_BILL_AMOUNT);
        assertFeeFailure(biller.code(), BigDecimal.ZERO, null,
                FeeCalculationException.Reason.INVALID_BILL_AMOUNT);
        assertFeeFailure(biller.code(), new BigDecimal("-1.00"), null,
                FeeCalculationException.Reason.INVALID_BILL_AMOUNT);
        assertFeeFailure(biller.code(), new BigDecimal("1.001"), null,
                FeeCalculationException.Reason.INVALID_BILL_AMOUNT);
        assertFeeFailure(biller.code(), new BigDecimal("100000000000000000.00"), null,
                FeeCalculationException.Reason.INVALID_BILL_AMOUNT);
        assertFeeFailure(biller.code(), new BigDecimal("99999999999999999.00"), null,
                FeeCalculationException.Reason.FINAL_AMOUNT_OVERFLOW);
        assertFeeFailure(biller.code(), BigDecimal.TEN, 0L,
                FeeCalculationException.Reason.INVALID_AGENT_ID);
    }

    private BillerFixture createBiller() {
        return createBiller("BILL_PAYMENT");
    }

    private BillerFixture createBiller(String serviceType) {
        String code = "FEE-" + UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO billers
                    (biller_code, biller_name, integration_protocol, processing_mode, biller_status, created_at)
                VALUES (?, ?, 'REST', 'SYNC', 'ACTIVE', ?)
                """, code, code, NOW);
        Long billerId = jdbcTemplate.queryForObject(
                "SELECT biller_id FROM billers WHERE biller_code = ?", Long.class, code);
        jdbcTemplate.update("""
                INSERT INTO biller_services
                    (biller_id, service_code, service_type, minimum_amount, maximum_amount, is_active)
                VALUES (?, 'DEFAULT', ?, 0.00, 99999999999999999.99, 1)
                """, billerId, serviceType);
        Long serviceId = jdbcTemplate.queryForObject(
                "SELECT service_id FROM biller_services WHERE biller_id = ?", Long.class, billerId);
        return new BillerFixture(code, billerId, serviceId);
    }

    private BillerFixture addService(BillerFixture biller, String serviceCode, String serviceType) {
        jdbcTemplate.update("""
                INSERT INTO biller_services
                    (biller_id, service_code, service_type, minimum_amount, maximum_amount, is_active)
                VALUES (?, ?, ?, 0.00, 99999999999999999.99, 1)
                """, biller.billerId(), serviceCode, serviceType);
        Long serviceId = jdbcTemplate.queryForObject(
                "SELECT service_id FROM biller_services WHERE biller_id = ? AND service_code = ?",
                Long.class,
                biller.billerId(),
                serviceCode);
        return new BillerFixture(biller.code(), biller.billerId(), serviceId);
    }

    private void addFixedRule(BillerFixture biller, BigDecimal fee, boolean enabled) {
        insertRule(biller.serviceId(), null, "SERVICE", "FIXED",
                fee, null, null, null, null, null, enabled, null, null);
    }

    private void addPercentageRule(BillerFixture biller, BigDecimal rate, BigDecimal minimumFee, boolean enabled) {
        insertRule(biller.serviceId(), null, "SERVICE", "PERCENTAGE",
                null, rate, minimumFee, null, null, null, enabled, null, null);
    }

    private void addTieredRule(BillerFixture biller, BigDecimal threshold, BigDecimal lower, BigDecimal upper) {
        insertRule(biller.serviceId(), null, "SERVICE", "TIERED",
                null, null, null, threshold, lower, upper, true, null, null);
    }

    private void addPromotion(BillerFixture biller, LocalDateTime validFrom, LocalDateTime validTo) {
        insertRule(null, biller.billerId(), "BILLER_PROMOTION", "FIXED",
                BigDecimal.ZERO, null, null, null, null, null, true, validFrom, validTo);
    }

    private void insertRule(
            Long serviceId, Long billerId, String scope, String method,
            BigDecimal fixedFee, BigDecimal rate, BigDecimal minimumFee,
            BigDecimal threshold, BigDecimal atOrBelow, BigDecimal above,
            boolean enabled, LocalDateTime validFrom, LocalDateTime validTo) {
        jdbcTemplate.update("""
                INSERT INTO fee_rules
                    (service_id, biller_id, rule_scope, calculation_method, fixed_fee, percentage_rate,
                     minimum_fee, tier_threshold, fee_at_or_below, fee_above, valid_from, valid_to,
                     is_enabled, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                serviceId, billerId, scope, method, fixedFee, rate, minimumFee,
                threshold, atOrBelow, above, validFrom, validTo, enabled, NOW);
    }

    private void assertFeeFailure(
            String billerCode, BigDecimal amount, Long agentId, FeeCalculationException.Reason reason) {
        assertThatThrownBy(() -> feeService.calculateFee(billerCode, amount, agentId))
                .isInstanceOfSatisfying(FeeCalculationException.class,
                        exception -> assertThat(exception.getReason()).isEqualTo(reason));
    }

    private void assertFeeFailure(
            String billerCode,
            String serviceCode,
            BigDecimal amount,
            Long agentId,
            FeeCalculationException.Reason reason) {
        assertThatThrownBy(() -> feeService.calculateFee(billerCode, serviceCode, amount, agentId))
                .isInstanceOfSatisfying(FeeCalculationException.class,
                        exception -> assertThat(exception.getReason()).isEqualTo(reason));
    }

    private static void assertAmounts(FeeResult result, String fee, String commission, String total) {
        assertThat(result.serviceFee()).isEqualByComparingTo(fee);
        assertThat(result.agentCommission()).isEqualByComparingTo(commission);
        assertThat(result.finalCustomerAmount()).isEqualByComparingTo(total);
    }

    private record BillerFixture(String code, Long billerId, Long serviceId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {

        @Bean
        @Primary
        Clock feeTestClock() {
            return Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
