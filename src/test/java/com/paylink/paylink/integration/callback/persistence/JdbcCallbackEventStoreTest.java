package com.paylink.paylink.integration.callback.persistence;

import com.paylink.paylink.integration.callback.CallbackEventStore;
import com.paylink.paylink.integration.callback.CallbackEventStoreContract;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The same rules as the in-memory store, on the real database tables. The data lives in the
 * database and not in the object, so a new store over the same tables is what a restart looks like.
 */
@SpringBootTest
class JdbcCallbackEventStoreTest extends CallbackEventStoreContract {

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTable() {
        jdbc.update("DELETE FROM processed_callback_events");
    }

    @Override
    protected CallbackEventStore newStore(Clock clock, Duration reservationTimeout) {
        return new JdbcCallbackEventStore(jdbc, clock, reservationTimeout);
    }

    @org.junit.jupiter.api.Test
    void aNewStoreOverTheSameTablesStillKnowsTheEvent() {
        store.tryReserve("TOPUPNET", "EVT-R", "PAY-1");
        store.markProcessed("TOPUPNET", "EVT-R");

        CallbackEventStore afterRestart = newStore(clock, timeout);

        org.junit.jupiter.api.Assertions.assertFalse(afterRestart.tryReserve("TOPUPNET", "EVT-R", "PAY-1"));
    }
}
