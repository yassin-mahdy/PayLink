package com.paylink.paylink.integration.callback.persistence;

import com.paylink.paylink.integration.callback.CallbackEventStore;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Callback events kept in the processed_callback_events table (migration V2), so they survive a restart.
 * The primary key is the second line of defence if two copies of one callback arrive together.
 */
public class JpaCallbackEventStore implements CallbackEventStore {

    private final ProcessedCallbackEventRepository repository;

    public JpaCallbackEventStore(ProcessedCallbackEventRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean isProcessed(String externalEventId) {
        return repository.existsById(externalEventId);
    }

    @Override
    public void markProcessed(String externalEventId, String paymentReference) {
        if (repository.existsById(externalEventId)) {
            return;
        }
        try {
            repository.saveAndFlush(new ProcessedCallbackEvent(externalEventId, paymentReference));
        } catch (DataIntegrityViolationException e) {
            // Another copy of the same callback was recorded first. The result is the same.
        }
    }
}
