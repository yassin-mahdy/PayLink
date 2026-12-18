package com.paylink.paylink.audit.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Optional<AuditLog> findByActionTypeAndTargetReference(String actionType, String targetReference);
}
