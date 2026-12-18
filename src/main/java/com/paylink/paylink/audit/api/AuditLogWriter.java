package com.paylink.paylink.audit.api;

import java.util.Optional;

/**
 * Minimal audit boundary for recording and identifying wallet financial movements.
 */
public interface AuditLogWriter {

    Long record(Long paymentId, String actionType, String targetType, String targetReference, String reason);

    Optional<Long> findAuditId(String actionType, String targetReference);
}
