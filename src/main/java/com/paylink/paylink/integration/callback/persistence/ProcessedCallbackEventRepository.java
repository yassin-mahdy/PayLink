package com.paylink.paylink.integration.callback.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedCallbackEventRepository extends JpaRepository<ProcessedCallbackEvent, String> {
}
