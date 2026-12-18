package com.paylink.paylink.integration.callback;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Keeps events in memory only. Used by tests; the application uses the database store. */
public class InMemoryCallbackEventStore implements CallbackEventStore {

    private enum State { PROCESSING, PROCESSED }

    private record Entry(State state, Instant reservedAt, String reservationToken) {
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
    public synchronized Optional<String> tryReserve(
            String billerCode, String externalEventId, String paymentReference) {
        Instant now = clock.instant();
        Entry current = events.get(key(billerCode, externalEventId));
        boolean stale = current != null
                && current.state() == State.PROCESSING
                && current.reservedAt().isBefore(now.minus(reservationTimeout));
        if (current == null || stale) {
            String token = UUID.randomUUID().toString();
            events.put(key(billerCode, externalEventId), new Entry(State.PROCESSING, now, token));
            return Optional.of(token);
        }
        return Optional.empty();
    }

    @Override
    public synchronized void markProcessed(
            String billerCode, String externalEventId, String reservationToken) {
        if (reservationToken == null) {
            return;
        }
        Entry current = events.get(key(billerCode, externalEventId));
        if (current != null
                && current.state() == State.PROCESSING
                && reservationToken.equals(current.reservationToken())) {
            events.put(
                    key(billerCode, externalEventId),
                    new Entry(State.PROCESSED, current.reservedAt(), current.reservationToken()));
        }
    }

    @Override
    public synchronized void release(
            String billerCode, String externalEventId, String reservationToken) {
        if (reservationToken == null) {
            return;
        }
        Entry current = events.get(key(billerCode, externalEventId));
        if (current != null
                && current.state() == State.PROCESSING
                && reservationToken.equals(current.reservationToken())) {
            events.remove(key(billerCode, externalEventId));
        }
    }

    private static String key(String billerCode, String externalEventId) {
        return billerCode + "|" + externalEventId;
    }
}
