package com.paylink.paylink.integration.callback;

import java.time.Clock;
import java.time.Duration;

class InMemoryCallbackEventStoreTest extends CallbackEventStoreContract {

    @Override
    protected CallbackEventStore newStore(Clock clock, Duration reservationTimeout) {
        return new InMemoryCallbackEventStore(clock, reservationTimeout);
    }
}
