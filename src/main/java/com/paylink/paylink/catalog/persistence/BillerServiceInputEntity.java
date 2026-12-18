package com.paylink.paylink.catalog.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "biller_service_inputs")
public class BillerServiceInputEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "input_id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private BillerServiceEntity service;

    @Column(name = "input_name", nullable = false, length = 60)
    private String inputName;

    @Column(name = "display_label", nullable = false, length = 100)
    private String displayLabel;

    @Column(name = "input_type", nullable = false, length = 20)
    private String inputType;

    @Column(name = "is_required", nullable = false)
    private boolean required;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    protected BillerServiceInputEntity() {
    }

    public BillerServiceInputEntity(BillerServiceEntity service, String inputName, String displayLabel,
            String inputType, boolean required, int displayOrder) {
        this.service = service;
        this.inputName = inputName;
        this.displayLabel = displayLabel;
        this.inputType = inputType;
        this.required = required;
        this.displayOrder = displayOrder;
    }

    public String getInputName() {
        return inputName;
    }

    public boolean isRequired() {
        return required;
    }
}