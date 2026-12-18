package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The rules every CallbackEventStore must follow. The in-memory store and the database store both run these. */
public abstract class CallbackEventStoreContract {

    protected final MutableClock clock = new MutableClock(Instant.parse("2026-12-18T10:00:00Z"));
    protected final Duration timeout = Duration.ofMinutes(5);
    protected CallbackEventStore store;

    protected abstract CallbackEventStore newStore(Clock clock, Duration reservationTimeout);

    @BeforeEach
    public void createStore() {
        store = newStore(clock, timeout);
    }

    @Test
    public void theFirstReservationWinsAndTheSecondIsRefused() {
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));

        assertFalse(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void theSameEventIdFromAnotherBillerIsADifferentEvent() {
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));

        assertTrue(store.tryReserve("AQUACO", "EVT-1", "PAY-2"));
    }

    @Test
    public void aProcessedEventStaysTakenForGood() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");
        store.markProcessed("TOPUPNET", "EVT-1");

        clock.advance(Duration.ofHours(1));

        assertFalse(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void aReleasedEventCanBeReservedAgain() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");
        store.release("TOPUPNET", "EVT-1");

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void aFreshReservationCannotBeTakenOver() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");

        clock.advance(Duration.ofMinutes(4));

        assertFalse(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void aReservationNeverFinishedCanBeTakenOverOnce() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");

        clock.advance(Duration.ofMinutes(6));

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
        assertFalse(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void releasingAProcessedEventDoesNotForgetIt() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");
        store.markProcessed("TOPUPNET", "EVT-1");

        store.release("TOPUPNET", "EVT-1");

        assertFalse(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1"));
    }

    @Test
    public void onlyOneOfManyCopiesArrivingTogetherWins() throws Exception {
        int copies = 8;
        ExecutorService pool = Executors.newFixedThreadPool(copies);
        CountDownLatch ready = new CountDownLatch(copies);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < copies; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return store.tryReserve("TOPUPNET", "EVT-C", "PAY-1");
            }));
        }
        ready.await();
        go.countDown();
        int winners = 0;
        for (Future<Boolean> result : results) {
            if (result.get(30, TimeUnit.SECONDS)) {
                winners++;
            }
        }
        pool.shutdown();

        assertEquals(1, winners);
    }
}
