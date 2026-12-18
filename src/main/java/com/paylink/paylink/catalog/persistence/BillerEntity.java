package com.paylink.paylink.catalog.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "billers")
public class BillerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "biller_id", nullable = false)
    private Long id;

    @Column(name = "biller_code", nullable = false, length = 40, unique = true)
    private String code;

    @Column(name = "biller_name", nullable = false, length = 120)
    private String name;

    @Column(name = "integration_protocol", nullable = false, length = 20)
    private String integrationProtocol;

    @Column(name = "processing_mode", nullable = false, length = 16)
    private String processingMode;

    @Column(name = "biller_status", nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "biller", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<BillerServiceEntity> services = new ArrayList<>();

    protected BillerEntity() {
    }

    public BillerEntity(String code, String name, String integrationProtocol, String processingMode,
            String status, LocalDateTime createdAt) {
        this.code = code;
        this.name = name;
        this.integrationProtocol = integrationProtocol;
        this.processingMode = processingMode;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<BillerServiceEntity> getServices() {
        return services;
    }

    public void addService(BillerServiceEntity service) {
        services.add(service);
    }
}