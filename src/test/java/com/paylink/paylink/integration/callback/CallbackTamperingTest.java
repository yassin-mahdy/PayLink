package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A callback whose signature does not match what was signed must never reach Payments. */
class CallbackTamperingTest {

    private final List<PaymentOutcome> received = new ArrayList<>();
    private final CallbackReceiver receiver = new CallbackReceiver("test-secret", received::add);

    private CallbackRequest signedWith(CallbackReceiver signer, String reference, String eventId, String status) {
        CallbackRequest unsigned = new CallbackRequest(reference, eventId, status, "TXN-1", "E-17", "declined", null);
        return new CallbackRequest(reference, eventId, status, "TXN-1", "E-17", "declined", signer.sign(unsigned));
    }

    private CallbackRequest original() {
        return signedWith(receiver, "PAY-1", "EVT-1", "FAILED");
    }

    private CallbackRequest withSignature(CallbackRequest request, String signature) {
        return new CallbackRequest(request.paymentReference(), request.externalEventId(), request.status(),
                request.billerTransactionReference(), request.errorCode(), request.message(), signature);
    }

    private void assertRejected(CallbackRequest request) {
        assertEquals(CallbackResult.REJECTED, receiver.handle(request));
        assertTrue(received.isEmpty());
    }

    @Test
    void aValidSignatureIsAccepted() {
        assertEquals(CallbackResult.ACCEPTED, receiver.handle(original()));
        assertEquals(1, received.size());
    }

    @Test
    void changingThePaymentReferenceAfterSigningIsRejected() {
        CallbackRequest signed = original();
        assertRejected(new CallbackRequest("PAY-OTHER", signed.externalEventId(), signed.status(),
                signed.billerTransactionReference(), signed.errorCode(), signed.message(), signed.signature()));
    }

    @Test
    void changingTheEventIdAfterSigningIsRejected() {
        CallbackRequest signed = original();
        assertRejected(new CallbackRequest(signed.paymentReference(), "EVT-OTHER", signed.status(),
                signed.billerTransactionReference(), signed.errorCode(), signed.message(), signed.signature()));
    }

    @Test
    void changingTheStatusAfterSigningIsRejected() {
        CallbackRequest signed = original();
        assertRejected(new CallbackRequest(signed.paymentReference(), signed.externalEventId(), "SUCCESS",
                signed.billerTransactionReference(), signed.errorCode(), signed.message(), signed.signature()));
    }

    @Test
    void aSignatureMadeWithAnotherSecretIsRejected() {
        CallbackReceiver other = new CallbackReceiver("another-secret", outcome -> { });
        assertRejected(signedWith(other, "PAY-1", "EVT-1", "FAILED"));
    }

    @Test
    void missingOrMalformedSignaturesAreRejected() {
        CallbackRequest signed = original();
        for (String bad : new String[] {null, "", " ", "not-hex", "zz".repeat(32),
                signed.signature().substring(1), signed.signature() + "00", signed.signature().toUpperCase() + "x"}) {
            assertRejected(withSignature(signed, bad));
        }
    }
}
