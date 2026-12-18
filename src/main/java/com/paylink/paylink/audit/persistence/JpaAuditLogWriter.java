package com.paylink.paylink.audit.persistence;

import com.paylink.paylink.audit.api.AuditLogWriter;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class JpaAuditLogWriter implements AuditLogWriter {

    private final AuditLogRepository auditLogRepository;

    public JpaAuditLogWriter(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    public Long record(Long paymentId, String actionType, String targetType, String targetReference, String reason) {
        return auditLogRepository.saveAndFlush(
                new AuditLog(paymentId, actionType, targetType, targetReference, reason, LocalDateTime.now()))
                .getId();
    }

    @Override
    public Optional<Long> findAuditId(String actionType, String targetReference) {
        return auditLogRepository.findByActionTypeAndTargetReference(actionType, targetReference)
                .map(AuditLog::getId);
    }
}
