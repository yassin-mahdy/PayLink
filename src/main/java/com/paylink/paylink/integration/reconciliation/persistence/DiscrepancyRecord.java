package com.paylink.paylink.integration.reconciliation.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "reconciliation_discrepancies",
        uniqueConstraints = @UniqueConstraint(columnNames = {"payment_reference", "reason"}))
public class DiscrepancyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "discrepancy_id")
    private Long id;

    @Column(name = "payment_reference", nullable = false, length = 120)
    private String paymentReference;

    @Column(name = "reason", nullable = false, length = 60)
    private String reason;

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;

    protected DiscrepancyRecord() {
    }

    public DiscrepancyRecord(String paymentReference, String reason, String message) {
        this.paymentReference = paymentReference;
        this.reason = reason;
        this.message = message;
        this.status = "OPEN";
        this.detectedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public String getReason() {
        return reason;
    }

    public String getMessage() {
        return message;
    }

    public String getStatus() {
        return status;
    }
}
