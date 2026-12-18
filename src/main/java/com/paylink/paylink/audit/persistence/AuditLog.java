package com.paylink.paylink.audit.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id", nullable = false)
    private Long id;

    @Column(name = "actor_account_id")
    private Long actorAccountId;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "action_type", nullable = false, length = 40)
    private String actionType;

    @Column(name = "target_type", nullable = false, length = 40)
    private String targetType;

    @Column(name = "target_reference", length = 120)
    private String targetReference;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    protected AuditLog() {
    }

    public AuditLog(Long paymentId, String actionType, String targetType, String targetReference,
            String reason, LocalDateTime occurredAt) {
        this.paymentId = paymentId;
        this.actionType = actionType;
        this.targetType = targetType;
        this.targetReference = targetReference;
        this.reason = reason;
        this.occurredAt = occurredAt;
    }

    public Long getId() {
        return id;
    }

    public String getActionType() {
        return actionType;
    }

    public String getTargetReference() {
        return targetReference;
    }
}
