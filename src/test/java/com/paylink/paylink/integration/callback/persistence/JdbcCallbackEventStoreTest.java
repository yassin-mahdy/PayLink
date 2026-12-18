package com.paylink.paylink.integration.callback.persistence;

import com.paylink.paylink.integration.callback.CallbackEventStore;
import com.paylink.paylink.integration.callback.CallbackEventStoreContract;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The same rules as the in-memory store, on the real database table. The table is built from the
 * Flyway migration file itself, so the test checks the SQL that production will run. The data lives
 * in the database and not in the object, so a new store over the same table is what a restart looks like.
 */
@SpringBootTest
class JdbcCallbackEventStoreTest extends CallbackEventStoreContract {

    @Autowired
    private JdbcTemplate jdbc;

    // H2 has no DATETIME2 (SQL Server only), so the test builds the table with TIMESTAMP.
    @BeforeEach
    void createTheTableFromTheMigration() throws IOException {
        jdbc.execute("DROP TABLE IF EXISTS processed_callback_events");
        try (InputStream in = new ClassPathResource(
                "db/migration/V5__processed_callback_events.sql").getInputStream()) {
            jdbc.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("DATETIME2", "TIMESTAMP"));
        }
    }

    @Override
    protected CallbackEventStore newStore(Clock clock, Duration reservationTimeout) {
        return new JdbcCallbackEventStore(jdbc, clock, reservationTimeout);
    }

    @org.junit.jupiter.api.Test
    void aNewStoreOverTheSameTablesStillKnowsTheEvent() {
        String token = store.tryReserve("TOPUPNET", "EVT-R", "PAY-1").orElseThrow();
        store.markProcessed("TOPUPNET", "EVT-R", token);

        CallbackEventStore afterRestart = newStore(clock, timeout);

        org.junit.jupiter.api.Assertions.assertTrue(afterRestart.tryReserve("TOPUPNET", "EVT-R", "PAY-1").isEmpty());
    }
}