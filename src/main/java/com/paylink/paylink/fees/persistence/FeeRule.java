package com.paylink.paylink.fees.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "fee_rules")
public class FeeRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "fee_rule_id", nullable = false)
    private Long id;

    @Column(name = "service_id")
    private Long serviceId;

    @Column(name = "biller_id")
    private Long billerId;

    @Column(name = "rule_scope", nullable = false, length = 20)
    private String ruleScope;

    @Column(name = "calculation_method", nullable = false, length = 16)
    private String calculationMethod;

    @Column(name = "fixed_fee", precision = 19, scale = 2)
    private BigDecimal fixedFee;

    @Column(name = "percentage_rate", precision = 9, scale = 4)
    private BigDecimal percentageRate;

    @Column(name = "minimum_fee", precision = 19, scale = 2)
    private BigDecimal minimumFee;

    @Column(name = "tier_threshold", precision = 19, scale = 2)
    private BigDecimal tierThreshold;

    @Column(name = "fee_at_or_below", precision = 19, scale = 2)
    private BigDecimal feeAtOrBelow;

    @Column(name = "fee_above", precision = 19, scale = 2)
    private BigDecimal feeAbove;

    @Column(name = "valid_from")
    private LocalDateTime validFrom;

    @Column(name = "valid_to")
    private LocalDateTime validTo;

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected FeeRule() {
    }

    public Long getId() {
        return id;
    }

    public Long getServiceId() {
        return serviceId;
    }

    public Long getBillerId() {
        return billerId;
    }

    public String getRuleScope() {
        return ruleScope;
    }

    public String getCalculationMethod() {
        return calculationMethod;
    }

    public BigDecimal getFixedFee() {
        return fixedFee;
    }

    public BigDecimal getPercentageRate() {
        return percentageRate;
    }

    public BigDecimal getMinimumFee() {
        return minimumFee;
    }

    public BigDecimal getTierThreshold() {
        return tierThreshold;
    }

    public BigDecimal getFeeAtOrBelow() {
        return feeAtOrBelow;
    }

    public BigDecimal getFeeAbove() {
        return feeAbove;
    }

    public LocalDateTime getValidFrom() {
        return validFrom;
    }

    public LocalDateTime getValidTo() {
        return validTo;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
