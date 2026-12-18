package com.paylink.paylink.integration.callback;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Keeps events in memory only. Used by tests; the application uses the database store. */
public class InMemoryCallbackEventStore implements CallbackEventStore {

    private enum State { PROCESSING, PROCESSED }

    private record Entry(State state, Instant reservedAt) {
    }

    private final Map<String, Entry> events = new HashMap<>();
    private final Clock clock;
    private final Duration reservationTimeout;

    public InMemoryCallbackEventStore() {
        this(Clock.systemUTC(), Duration.ofMinutes(5));
    }

    public InMemoryCallbackEventStore(Clock clock, Duration reservationTimeout) {
        this.clock = clock;
        this.reservationTimeout = reservationTimeout;
    }

    @Override
    public synchronized boolean tryReserve(String billerCode, String externalEventId, String paymentReference) {
        Instant now = clock.instant();
        Entry current = events.get(key(billerCode, externalEventId));
        boolean stale = current != null
                && current.state() == State.PROCESSING
                && current.reservedAt().isBefore(now.minus(reservationTimeout));
        if (current == null || stale) {
            events.put(key(billerCode, externalEventId), new Entry(State.PROCESSING, now));
            return true;
        }
        return false;
    }

    @Override
    public synchronized void markProcessed(String billerCode, String externalEventId) {
        Entry current = events.get(key(billerCode, externalEventId));
        if (current != null) {
            events.put(key(billerCode, externalEventId), new Entry(State.PROCESSED, current.reservedAt()));
        }
    }

    @Override
    public synchronized void release(String billerCode, String externalEventId) {
        Entry current = events.get(key(billerCode, externalEventId));
        if (current != null && current.state() == State.PROCESSING) {
            events.remove(key(billerCode, externalEventId));
        }
    }

    private static String key(String billerCode, String externalEventId) {
        return billerCode + "|" + externalEventId;
    }
}
