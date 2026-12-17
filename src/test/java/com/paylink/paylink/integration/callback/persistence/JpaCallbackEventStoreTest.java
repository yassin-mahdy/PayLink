package com.paylink.paylink.integration.callback.persistence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.callback.CallbackEventStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaCallbackEventStoreTest {

    @Autowired
    private CallbackEventStore store;

    @Test
    void anEventIsUnknownUntilItIsMarkedProcessed() {
        assertFalse(store.isProcessed("EVT-A"));

        store.markProcessed("EVT-A", "PAY-1");

        assertTrue(store.isProcessed("EVT-A"));
    }

    @Test
    void markingTheSameEventTwiceIsNotAnError() {
        store.markProcessed("EVT-B", "PAY-1");

        assertDoesNotThrow(() -> store.markProcessed("EVT-B", "PAY-1"));
        assertTrue(store.isProcessed("EVT-B"));
    }

    @Test
    void differentEventsAreRememberedSeparately() {
        store.markProcessed("EVT-C", "PAY-1");

        assertFalse(store.isProcessed("EVT-D"));
    }
}
