package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CallbackReceiverRestartTest {

    private final CallbackEventStore store = new InMemoryCallbackEventStore();
    private final List<PaymentOutcome> received = new ArrayList<>();

    private CallbackReceiver newReceiver(PaymentOutcomeSink sink) {
        return new CallbackReceiver("test-secret", sink, store);
    }

    private static CallbackRequest signed(CallbackReceiver receiver, String eventId) {
        CallbackRequest unsigned = new CallbackRequest("PAY-1", eventId, "SUCCESS", "TXN-1", null, "ok", null);
        return new CallbackRequest("PAY-1", eventId, "SUCCESS", "TXN-1", null, "ok", receiver.sign(unsigned));
    }

    @Test
    void aCallbackSeenBeforeARestartIsStillADuplicate() {
        CallbackReceiver beforeRestart = newReceiver(received::add);
        beforeRestart.handle(signed(beforeRestart, "EVT-1"));

        CallbackReceiver afterRestart = newReceiver(received::add);
        CallbackResult result = afterRestart.handle(signed(afterRestart, "EVT-1"));

        assertEquals(CallbackResult.DUPLICATE, result);
        assertEquals(1, received.size());
    }

    @Test
    void aCallbackThatPaymentsRefusedIsNotRememberedSoItCanBeSentAgain() {
        CallbackReceiver failing = newReceiver(outcome -> {
            throw new IllegalStateException("payments down");
        });
        CallbackRequest request = signed(failing, "EVT-2");
        assertThrows(IllegalStateException.class, () -> failing.handle(request));

        CallbackReceiver working = newReceiver(received::add);
        CallbackResult result = working.handle(signed(working, "EVT-2"));

        assertEquals(CallbackResult.ACCEPTED, result);
        assertEquals(1, received.size());
    }
}
