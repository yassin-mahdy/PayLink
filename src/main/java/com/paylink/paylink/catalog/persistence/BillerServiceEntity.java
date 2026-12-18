package com.paylink.paylink.catalog.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "biller_services")
public class BillerServiceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "service_id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "biller_id", nullable = false)
    private BillerEntity biller;

    @Column(name = "service_code", nullable = false, length = 40)
    private String serviceCode;

    @Column(name = "service_type", nullable = false, length = 20)
    private String serviceType;

    @Column(name = "minimum_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal minimumAmount;

    @Column(name = "maximum_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal maximumAmount;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @OneToMany(mappedBy = "service", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<BillerServiceInputEntity> inputs = new ArrayList<>();

    protected BillerServiceEntity() {
    }

    public BillerServiceEntity(BillerEntity biller, String serviceCode, String serviceType,
            BigDecimal minimumAmount, BigDecimal maximumAmount, boolean active) {
        this.biller = biller;
        this.serviceCode = serviceCode;
        this.serviceType = serviceType;
        this.minimumAmount = minimumAmount;
        this.maximumAmount = maximumAmount;
        this.active = active;
    }

    public String getServiceCode() {
        return serviceCode;
    }

    public BigDecimal getMinimumAmount() {
        return minimumAmount;
    }

    public void setMinimumAmount(BigDecimal minimumAmount) {
        this.minimumAmount = minimumAmount;
    }

    public BigDecimal getMaximumAmount() {
        return maximumAmount;
    }

    public void setMaximumAmount(BigDecimal maximumAmount) {
        this.maximumAmount = maximumAmount;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<BillerServiceInputEntity> getInputs() {
        return inputs;
    }

    public void addInput(BillerServiceInputEntity input) {
        inputs.add(input);
    }
}
