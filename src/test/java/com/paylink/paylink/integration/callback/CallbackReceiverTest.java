package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.api.BillerOutcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CallbackReceiverTest {

    private final List<PaymentOutcome> received = new ArrayList<>();
    private final CallbackReceiver receiver = new CallbackReceiver("test-secret", received::add);

    private CallbackRequest signed(String reference, String eventId, String status) {
        CallbackRequest unsigned = new CallbackRequest(reference, eventId, status, "TXN-1", null, "ok", null);
        return new CallbackRequest(reference, eventId, status, "TXN-1", null, "ok", receiver.sign(unsigned));
    }

    @Test
    void aSuccessCallbackReachesPaymentsAsOneOutcome() {
        CallbackResult result = receiver.handle(signed("PAY-1", "EVT-1", "SUCCESS"));

        assertEquals(CallbackResult.ACCEPTED, result);
        assertEquals(1, received.size());
        assertEquals("PAY-1", received.get(0).paymentReference());
        assertEquals(BillerOutcome.SUCCESS, received.get(0).outcome());
        assertEquals(PaymentOutcome.Source.CALLBACK, received.get(0).source());
    }

    @Test
    void theSameCallbackTwiceIsPassedOnlyOnce() {
        receiver.handle(signed("PAY-1", "EVT-1", "SUCCESS"));

        CallbackResult second = receiver.handle(signed("PAY-1", "EVT-1", "SUCCESS"));

        assertEquals(CallbackResult.DUPLICATE, second);
        assertEquals(1, received.size());
    }

    @Test
    void aWrongSignatureIsRejectedAndNothingIsPassed() {
        CallbackRequest forged = new CallbackRequest("PAY-1", "EVT-1", "SUCCESS", "TXN-1", null, "ok", "bad");

        assertEquals(CallbackResult.REJECTED, receiver.handle(forged));
        assertTrue(received.isEmpty());
    }

    @Test
    void aMissingSignatureIsRejected() {
        CallbackRequest unsigned = new CallbackRequest("PAY-1", "EVT-1", "SUCCESS", "TXN-1", null, "ok", null);

        assertEquals(CallbackResult.REJECTED, receiver.handle(unsigned));
        assertTrue(received.isEmpty());
    }

    @Test
    void aFailedCallbackIsPassedAsFailed() {
        receiver.handle(signed("PAY-2", "EVT-2", "FAILED"));

        assertEquals(BillerOutcome.FAILED, received.get(0).outcome());
    }

    @Test
    void anUnsupportedStatusIsNeverTreatedAsSuccess() {
        CallbackResult result = receiver.handle(signed("PAY-3", "EVT-3", "WHATEVER"));

        assertEquals(CallbackResult.INVALID, result);
        assertTrue(received.isEmpty());
    }

    @Test
    void ifPaymentsFailsTheSameCallbackCanBeRetried() {
        CallbackReceiver failing = new CallbackReceiver("test-secret", outcome -> {
            throw new IllegalStateException("payments down");
        });
        CallbackRequest unsigned = new CallbackRequest("PAY-4", "EVT-4", "SUCCESS", "TXN-4", null, "ok", null);
        CallbackRequest request = new CallbackRequest("PAY-4", "EVT-4", "SUCCESS", "TXN-4", null, "ok",
                failing.sign(unsigned));

        assertThrows(IllegalStateException.class, () -> failing.handle(request));
        assertThrows(IllegalStateException.class, () -> failing.handle(request));
    }
}
