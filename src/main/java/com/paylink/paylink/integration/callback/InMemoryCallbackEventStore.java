package com.paylink.paylink.integration.callback;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps events in memory only. Used by tests; the application uses the database store. */
public class InMemoryCallbackEventStore implements CallbackEventStore {

    private final Set<String> events = ConcurrentHashMap.newKeySet();

    @Override
    public boolean isProcessed(String externalEventId) {
        return events.contains(externalEventId);
    }

    @Override
    public void markProcessed(String externalEventId, String paymentReference) {
        events.add(externalEventId);
    }
}
