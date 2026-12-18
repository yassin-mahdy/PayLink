package com.paylink.paylink.integration.reconciliation.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscrepancyRepository extends JpaRepository<DiscrepancyRecord, Long> {

    boolean existsByPaymentReferenceAndReason(String paymentReference, String reason);

    List<DiscrepancyRecord> findByPaymentReference(String paymentReference);
}
