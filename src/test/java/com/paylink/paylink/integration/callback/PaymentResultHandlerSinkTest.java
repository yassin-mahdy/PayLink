package com.paylink.paylink.integration.callback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaymentResultHandlerSinkTest {

    private static final String SECRET = "test-secret";

    private final List<PaymentResult> received = new ArrayList<>();
    private final PaymentResultHandler handler = received::add;

    private static PaymentOutcome outcome() {
        return new PaymentOutcome("PAY-1", BillerOutcome.SUCCESS, "TX-9", "E0", "done",
                PaymentOutcome.Source.CALLBACK, "EVT-1");
    }

    @Test
    void passesEveryFieldToPayments() {
        PaymentResultHandlerSink sink = new PaymentResultHandlerSink(() -> handler);

        sink.accept(outcome());

        assertThat(received).containsExactly(
                new PaymentResult("PAY-1", "EVT-1", BillerOutcome.SUCCESS, "TX-9", "E0", "done"));
    }

    @Test
    void failsWhenPaymentsHasNoHandlerYet() {
        PaymentResultHandlerSink sink = new PaymentResultHandlerSink(() -> null);

        assertThatThrownBy(() -> sink.accept(outcome())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void letsAPaymentsFailureReachTheCaller() {
        PaymentResultHandlerSink sink = new PaymentResultHandlerSink(() -> result -> {
            throw new IllegalArgumentException("unknown payment");
        });

        assertThatThrownBy(() -> sink.accept(outcome())).isInstanceOf(IllegalArgumentException.class);
    }

    private CallbackRequest signed(CallbackReceiver receiver, String eventId) {
        CallbackRequest unsigned = new CallbackRequest("PAY-1", eventId, "SUCCESS", "TX-9", null, "done", null);
        return new CallbackRequest("PAY-1", eventId, "SUCCESS", "TX-9", null, "done", receiver.sign(unsigned));
    }

    @Test
    void aSignedCallbackReachesPaymentsOnceEvenWhenTheBillerSendsItTwice() {
        CallbackReceiver receiver = new CallbackReceiver(SECRET, new PaymentResultHandlerSink(() -> handler));
        CallbackRequest request = signed(receiver, "EVT-1");

        assertThat(receiver.handle(request)).isEqualTo(CallbackResult.ACCEPTED);
        assertThat(receiver.handle(request)).isEqualTo(CallbackResult.DUPLICATE);

        assertThat(received).hasSize(1);
        assertThat(received.get(0).externalEventId()).isEqualTo("EVT-1");
    }

    @Test
    void aCallbackIsNotLostWhenPaymentsIsNotReadyAndCanBeResent() {
        List<PaymentResultHandler> available = new ArrayList<>();
        CallbackReceiver receiver = new CallbackReceiver(SECRET,
                new PaymentResultHandlerSink(() -> available.isEmpty() ? null : available.get(0)));
        CallbackRequest request = signed(receiver, "EVT-2");

        assertThatThrownBy(() -> receiver.handle(request)).isInstanceOf(IllegalStateException.class);

        available.add(handler);
        assertThat(receiver.handle(request)).isEqualTo(CallbackResult.ACCEPTED);
        assertThat(received).hasSize(1);
    }
}