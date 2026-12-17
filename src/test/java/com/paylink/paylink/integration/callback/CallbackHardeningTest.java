package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.api.BillerOutcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/**
 * Hardening of the callback receiver:
 * the signature covers every field, bad input is answered INVALID (HTTP 400),
 * and only the four known statuses are accepted.
 */
class CallbackHardeningTest {

    private final List<PaymentOutcome> received = new ArrayList<>();
    private final CallbackReceiver receiver = new CallbackReceiver("test-secret", received::add);

    private CallbackRequest signed(String reference, String eventId, String status,
                                   String transaction, String errorCode, String message) {
        CallbackRequest unsigned =
                new CallbackRequest(reference, eventId, status, transaction, errorCode, message, null);
        return new CallbackRequest(reference, eventId, status, transaction, errorCode, message,
                receiver.sign(unsigned));
    }

    private CallbackRequest validSigned() {
        return signed("PAY-1", "EVT-1", "FAILED", "TXN-1", "E-17", "declined");
    }

    @Test
    void changingTheMessageAfterSigningIsRejected() {
        CallbackRequest original = validSigned();
        CallbackRequest tampered = new CallbackRequest(original.paymentReference(),
                original.externalEventId(), original.status(), original.billerTransactionReference(),
                original.errorCode(), "changed", original.signature());

        assertEquals(CallbackResult.REJECTED, receiver.handle(tampered));
        assertTrue(received.isEmpty());
    }

    @Test
    void changingTheErrorCodeAfterSigningIsRejected() {
        CallbackRequest original = validSigned();
        CallbackRequest tampered = new CallbackRequest(original.paymentReference(),
                original.externalEventId(), original.status(), original.billerTransactionReference(),
                "E-00", original.message(), original.signature());

        assertEquals(CallbackResult.REJECTED, receiver.handle(tampered));
        assertTrue(received.isEmpty());
    }

    @Test
    void changingTheBillerTransactionReferenceAfterSigningIsRejected() {
        CallbackRequest original = validSigned();
        CallbackRequest tampered = new CallbackRequest(original.paymentReference(),
                original.externalEventId(), original.status(), "TXN-999",
                original.errorCode(), original.message(), original.signature());

        assertEquals(CallbackResult.REJECTED, receiver.handle(tampered));
        assertTrue(received.isEmpty());
    }

    @Test
    void movingTextAcrossTheSeparatorGivesADifferentSignature() {
        String first = receiver.sign(
                new CallbackRequest("A", "B|C", "SUCCESS", null, null, null, null));
        String second = receiver.sign(
                new CallbackRequest("A|B", "C", "SUCCESS", null, null, null, null));

        assertNotEquals(first, second);
    }

    @Test
    void aMissingEventIdIsInvalidAndNothingIsPassed() {
        CallbackRequest request = signed("PAY-1", null, "SUCCESS", "TXN-1", null, null);

        assertEquals(CallbackResult.INVALID, receiver.handle(request));
        assertTrue(received.isEmpty());
    }

    @Test
    void aBlankPaymentReferenceIsInvalidAndNothingIsPassed() {
        CallbackRequest request = signed("  ", "EVT-1", "SUCCESS", "TXN-1", null, null);

        assertEquals(CallbackResult.INVALID, receiver.handle(request));
        assertTrue(received.isEmpty());
    }

    @Test
    void aMissingStatusIsInvalid() {
        CallbackRequest request = signed("PAY-1", "EVT-1", null, "TXN-1", null, null);

        assertEquals(CallbackResult.INVALID, receiver.handle(request));
        assertTrue(received.isEmpty());
    }

    @Test
    void anUnsupportedStatusIsInvalidAndNeverBecomesUnknown() {
        CallbackRequest request = signed("PAY-1", "EVT-1", "WHATEVER", "TXN-1", null, null);

        assertEquals(CallbackResult.INVALID, receiver.handle(request));
        assertTrue(received.isEmpty());
    }

    @Test
    void aSignedInvalidRequestDoesNotUseUpItsEventId() {
        receiver.handle(signed("PAY-1", "EVT-1", "WHATEVER", "TXN-1", null, null));

        CallbackResult retry = receiver.handle(signed("PAY-1", "EVT-1", "SUCCESS", "TXN-1", null, null));

        assertEquals(CallbackResult.ACCEPTED, retry);
        assertEquals(1, received.size());
    }

    @Test
    void allFourKnownStatusesAreAccepted() {
        receiver.handle(signed("PAY-1", "EVT-1", "SUCCESS", null, null, null));
        receiver.handle(signed("PAY-1", "EVT-2", "FAILED", null, null, null));
        receiver.handle(signed("PAY-1", "EVT-3", "PENDING", null, null, null));
        receiver.handle(signed("PAY-1", "EVT-4", "UNKNOWN", null, null, null));

        assertEquals(List.of(BillerOutcome.SUCCESS, BillerOutcome.FAILED,
                        BillerOutcome.PENDING, BillerOutcome.UNKNOWN),
                received.stream().map(PaymentOutcome::outcome).toList());
    }

    @Test
    void theControllerAnswersBadRequestForAnInvalidCallback() {
        CallbackController controller = new CallbackController(receiver);
        CallbackRequest request = signed("PAY-1", null, "SUCCESS", null, null, null);

        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> controller.receive(request));

        assertEquals(400, error.getStatusCode().value());
        assertTrue(received.isEmpty());
    }
}
