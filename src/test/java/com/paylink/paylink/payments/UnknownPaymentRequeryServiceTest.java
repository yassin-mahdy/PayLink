package com.paylink.paylink.payments;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.paylink.integration.adapter.BillerAdapter;
import com.paylink.paylink.integration.adapter.BillerAdapterFactory;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.StatusRequeryClaim;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.UnknownPaymentCandidate;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class UnknownPaymentRequeryServiceTest {

    private static final String PAYMENT_REFERENCE = "PAY-UNKNOWN-1";
    private static final LocalDateTime UNKNOWN_SINCE = LocalDateTime.of(2026, 12, 18, 10, 0);
    private static final LocalDateTime FIRST_REQUERY = UNKNOWN_SINCE.plusMinutes(1);

    private final JdbcPaymentStore paymentStore = mock(JdbcPaymentStore.class);
    private final BillerAdapter adapter = mock(BillerAdapter.class);
    private final PaymentResultHandler resultHandler = mock(PaymentResultHandler.class);

    @Test
    void statusRequeryUsesReadOnlyBillerOperationAndKeepsUnknownWhenUnconfirmed() {
        UnknownPaymentCandidate candidate = candidate(0, null);
        StatusRequeryClaim claim = claim(2);
        when(paymentStore.findUnknownPayments()).thenReturn(List.of(candidate));
        when(paymentStore.claimUnknownStatusCheck(PAYMENT_REFERENCE, FIRST_REQUERY)).thenReturn(Optional.of(claim));
        when(adapter.billerCode()).thenReturn("WATER");
        when(adapter.checkPaymentStatus(any(BillerStatusRequest.class)))
                .thenReturn(new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "PENDING", "Still processing"));

        service().requeryDueUnknownPayments();

        verify(adapter).checkPaymentStatus(new BillerStatusRequest(PAYMENT_REFERENCE, "WATER", null));
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));
        verify(resultHandler, never()).handle(any());
        verify(paymentStore).completeUnknownStatusCheck(
                claim, "UNKNOWN", "PENDING", "Still processing", FIRST_REQUERY);
    }

    @Test
    void confirmedStatusIsPassedToPaymentResultHandler() {
        UnknownPaymentCandidate candidate = candidate(0, null);
        StatusRequeryClaim claim = claim(2);
        when(paymentStore.findUnknownPayments()).thenReturn(List.of(candidate));
        when(paymentStore.claimUnknownStatusCheck(PAYMENT_REFERENCE, FIRST_REQUERY)).thenReturn(Optional.of(claim));
        when(adapter.billerCode()).thenReturn("WATER");
        when(adapter.checkPaymentStatus(any(BillerStatusRequest.class)))
                .thenReturn(new BillerPaymentResult(BillerOutcome.SUCCESS, "BILLER-TXN", null, "Paid"));

        service().requeryDueUnknownPayments();

        verify(resultHandler).handleStatusRequeryResult(org.mockito.ArgumentMatchers.argThat(result ->
                PAYMENT_REFERENCE.equals(result.paymentReference())
                        && "STATUS-REQUERY-2".equals(result.externalEventId())
                        && result.outcome() == BillerOutcome.SUCCESS), org.mockito.ArgumentMatchers.eq(2));
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));
        verify(paymentStore).recordConfirmedStatusCheckResponse(
                claim, "SUCCESS", "BILLER-TXN", null, "Paid", FIRST_REQUERY);
    }

    @Test
    void persistedConfirmedResponseIsRecoveredWithoutCallingBillerAgain() {
        JdbcPaymentStore.ConfirmedStatusCheck stagedResponse = new JdbcPaymentStore.ConfirmedStatusCheck(
                17L, 2, PAYMENT_REFERENCE, "WATER", "FAILED",
                "BILLER-TXN", "DECLINED", "Not paid");
        when(paymentStore.findConfirmedStatusChecks()).thenReturn(
                List.of(stagedResponse), List.of(stagedResponse), List.of());
        doThrow(new IllegalStateException("wallet transaction rolled back"))
                .doNothing()
                .when(resultHandler)
                .handleStatusRequeryResult(any(), eq(2));

        service().requeryDueUnknownPayments();
        service().requeryDueUnknownPayments();

        verify(resultHandler, times(2)).handleStatusRequeryResult(
                org.mockito.ArgumentMatchers.argThat(result ->
                        PAYMENT_REFERENCE.equals(result.paymentReference())
                                && "STATUS-REQUERY-2".equals(result.externalEventId())
                                && result.outcome() == BillerOutcome.FAILED
                                && "BILLER-TXN".equals(result.billerTransactionReference())),
                org.mockito.ArgumentMatchers.eq(2));
        verify(adapter, never()).checkPaymentStatus(any(BillerStatusRequest.class));
        verify(paymentStore, never()).claimUnknownStatusCheck(any(), any());
    }

    @Test
    void queryIsNotClaimedBeforeItsRetryDelayOrAfterThreeChecks() {
        when(paymentStore.findUnknownPayments()).thenReturn(List.of(
                new UnknownPaymentCandidate(
                        17L, PAYMENT_REFERENCE, "WATER", UNKNOWN_SINCE.plusSeconds(1), 0, null, 0),
                candidate(3, UNKNOWN_SINCE.plusMinutes(6))));

        service().requeryDueUnknownPayments();

        verify(paymentStore, never()).claimUnknownStatusCheck(any(), any());
        verify(adapter, never()).checkPaymentStatus(any());
    }

    private static UnknownPaymentCandidate candidate(int checks, LocalDateTime lastCheck) {
        return new UnknownPaymentCandidate(
                17L, PAYMENT_REFERENCE, "WATER", UNKNOWN_SINCE, checks, lastCheck, 0);
    }

    private static StatusRequeryClaim claim(int attemptNumber) {
        return new StatusRequeryClaim(17L, attemptNumber, PAYMENT_REFERENCE, "WATER");
    }

    private UnknownPaymentRequeryService service() {
        when(adapter.billerCode()).thenReturn("WATER");
        return new UnknownPaymentRequeryService(
                paymentStore,
                new BillerAdapterFactory(List.of(adapter)),
                resultHandler,
                Clock.fixed(FIRST_REQUERY.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }
}
