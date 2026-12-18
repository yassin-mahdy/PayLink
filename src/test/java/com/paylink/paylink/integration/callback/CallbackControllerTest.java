package com.paylink.paylink.integration.callback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class CallbackControllerTest {

    private final List<PaymentOutcome> received = new ArrayList<>();
    private final CallbackReceiver receiver = new CallbackReceiver("test-secret", received::add);
    private final CallbackController controller = new CallbackController(receiver);

    private CallbackRequest signed(String reference, String eventId, String status) {
        CallbackRequest unsigned = new CallbackRequest(reference, eventId, status, "TXN-1", null, null, null);
        return new CallbackRequest(reference, eventId, status, "TXN-1", null, null, receiver.sign(unsigned));
    }

    @Test
    void validCallbackIsAcceptedAndReachesPaymentsOnce() {
        controller.receive(signed("PAY-1", "EVT-1", "SUCCESS"));

        assertEquals(1, received.size());
    }

    @Test
    void sameCallbackTwiceIsAnsweredOkButForwardedOnce() {
        controller.receive(signed("PAY-1", "EVT-1", "SUCCESS"));
        controller.receive(signed("PAY-1", "EVT-1", "SUCCESS"));

        assertEquals(1, received.size());
    }

    @Test
    void wrongSignatureGivesUnauthorizedAndNothingIsForwarded() {
        CallbackRequest forged = new CallbackRequest(
                "PAY-1", "EVT-1", "SUCCESS", "TXN-1", null, null, "bad-signature");

        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> controller.receive(forged));

        assertEquals(401, error.getStatusCode().value());
        assertEquals(0, received.size());
    }
}
