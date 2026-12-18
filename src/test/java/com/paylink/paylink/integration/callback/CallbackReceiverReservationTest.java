package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CallbackReceiverReservationTest {

    private static CallbackRequest signed(CallbackReceiver receiver, String eventId) {
        CallbackRequest unsigned = new CallbackRequest("PAY-1", eventId, "SUCCESS", "TXN-1", null, "ok", null);
        return new CallbackRequest("PAY-1", eventId, "SUCCESS", "TXN-1", null, "ok", receiver.sign(unsigned));
    }

    /** A store that only writes down which calls were made and with which token. */
    private static CallbackEventStore recording(List<String> calls) {
        return new CallbackEventStore() {
            @Override
            public Optional<String> tryReserve(String billerCode, String externalEventId, String paymentReference) {
                calls.add("reserve");
                return Optional.of("tok-1");
            }

            @Override
            public void markProcessed(String billerCode, String externalEventId, String reservationToken) {
                calls.add("processed:" + reservationToken);
            }

            @Override
            public void release(String billerCode, String externalEventId, String reservationToken) {
                calls.add("release:" + reservationToken);
            }
        };
    }

    @Test
    void theEventIsTakenBeforePaymentsAndMarkedProcessedOnlyAfter() {
        List<String> calls = new ArrayList<>();
        CallbackReceiver receiver = new CallbackReceiver(
                "TOPUPNET", "test-secret", outcome -> calls.add("payments"), recording(calls));

        CallbackResult result = receiver.handle(signed(receiver, "EVT-1"));

        assertEquals(CallbackResult.ACCEPTED, result);
        assertEquals(List.of("reserve", "payments", "processed:tok-1"), calls);
    }

    @Test
    void ifPaymentsRefusesTheEventIsReleasedAndNeverMarkedProcessed() {
        List<String> calls = new ArrayList<>();
        CallbackReceiver receiver = new CallbackReceiver("TOPUPNET", "test-secret", outcome -> {
            throw new IllegalStateException("payments down");
        }, recording(calls));
        CallbackRequest request = signed(receiver, "EVT-1");

        assertThrows(IllegalStateException.class, () -> receiver.handle(request));

        assertEquals(List.of("reserve", "release:tok-1"), calls);
    }

    @Test
    void aSecondCopyArrivingWhileTheFirstIsBeingProcessedIsADuplicate() {
        List<PaymentOutcome> received = new ArrayList<>();
        List<CallbackResult> whileProcessing = new ArrayList<>();
        CallbackReceiver[] receiver = new CallbackReceiver[1];
        CallbackRequest[] request = new CallbackRequest[1];
        PaymentOutcomeSink sink = outcome -> {
            received.add(outcome);
            if (whileProcessing.isEmpty()) {
                whileProcessing.add(receiver[0].handle(request[0]));
            }
        };
        receiver[0] = new CallbackReceiver("TOPUPNET", "test-secret", sink, new InMemoryCallbackEventStore());
        request[0] = signed(receiver[0], "EVT-1");

        CallbackResult first = receiver[0].handle(request[0]);

        assertEquals(CallbackResult.ACCEPTED, first);
        assertEquals(CallbackResult.DUPLICATE, whileProcessing.get(0));
        assertEquals(1, received.size());
    }

    @Test
    void theSameEventIdFromAnotherBillerIsNotADuplicate() {
        List<PaymentOutcome> received = new ArrayList<>();
        CallbackEventStore shared = new InMemoryCallbackEventStore();
        CallbackReceiver topUpNet = new CallbackReceiver("TOPUPNET", "test-secret", received::add, shared);
        CallbackReceiver otherBiller = new CallbackReceiver("OTHERBILLER", "test-secret", received::add, shared);

        CallbackResult first = topUpNet.handle(signed(topUpNet, "EVT-1"));
        CallbackResult second = otherBiller.handle(signed(otherBiller, "EVT-1"));

        assertEquals(CallbackResult.ACCEPTED, first);
        assertEquals(CallbackResult.ACCEPTED, second);
        assertEquals(2, received.size());
    }
}
