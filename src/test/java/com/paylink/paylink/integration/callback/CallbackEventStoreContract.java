package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isPresent());

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void theSameEventIdFromAnotherBillerIsADifferentEvent() {
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isPresent());

        assertTrue(store.tryReserve("AQUACO", "EVT-1", "PAY-2").isPresent());
    }

    @Test
    public void aProcessedEventStaysTakenForGood() {
        String token = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        store.markProcessed("TOPUPNET", "EVT-1", token);

        clock.advance(Duration.ofHours(1));

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void aReleasedEventCanBeReservedAgain() {
        String token = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        store.release("TOPUPNET", "EVT-1", token);

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isPresent());
    }

    @Test
    public void aFreshReservationCannotBeTakenOver() {
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1");

        clock.advance(Duration.ofMinutes(4));

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void aReservationNeverFinishedCanBeTakenOverOnceWithANewToken() {
        String firstToken = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();

        clock.advance(Duration.ofMinutes(6));

        String secondToken = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        assertNotEquals(firstToken, secondToken);
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void staleWorkerCannotMarkTakenOverReservationAsProcessed() {
        String workerAToken = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        clock.advance(Duration.ofMinutes(6));
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();

        store.markProcessed("TOPUPNET", "EVT-1", workerAToken);

        // Because the event must still be PROCESSING (owned by Worker B), it can be taken over again after timeout.
        clock.advance(Duration.ofMinutes(6));
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isPresent());
    }

    @Test
    public void staleWorkerCannotReleaseTakenOverReservation() {
        String workerAToken = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        clock.advance(Duration.ofMinutes(6));
        store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();

        store.release("TOPUPNET", "EVT-1", workerAToken);

        // Worker B's reservation must still be active.
        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void releasingAProcessedEventDoesNotForgetIt() {
        String token = store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").orElseThrow();
        store.markProcessed("TOPUPNET", "EVT-1", token);

        store.release("TOPUPNET", "EVT-1", token);

        assertTrue(store.tryReserve("TOPUPNET", "EVT-1", "PAY-1").isEmpty());
    }

    @Test
    public void onlyOneOfManyCopiesArrivingTogetherWins() throws Exception {
        int copies = 8;
        ExecutorService pool = Executors.newFixedThreadPool(copies);
        CountDownLatch ready = new CountDownLatch(copies);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Optional<String>>> results = new ArrayList<>();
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
        for (Future<Optional<String>> result : results) {
            if (result.get(30, TimeUnit.SECONDS).isPresent()) {
                winners++;
            }
        }
        pool.shutdown();

        assertEquals(1, winners);
    }
}
