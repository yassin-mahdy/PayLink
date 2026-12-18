package com.paylink.paylink.payments.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class JdbcPaymentResultHandlerTest {

    private static final String REFERENCE = "PAY-1";
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void successfulPaymentCapturesHeldFunds() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", null, null);

        handler.handle(success());

        verify(wallet).captureHeldFunds(REFERENCE);
    }

    @Test
    void successfulPaymentCreditsAssignedAgentCommissionExactlyOnce() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, new BigDecimal("3.25"));

        handler.handle(success());
        handler.handle(success());

        verify(wallet).captureHeldFunds(REFERENCE);
        verify(wallet).creditAgentCommission(42L, new BigDecimal("3.25"), REFERENCE);
    }

    @Test
    void successfulPaymentWithoutAgentDoesNotCreditCommission() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", null, new BigDecimal("3.25"));

        handler.handle(success());

        verify(wallet, never()).creditAgentCommission(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void successfulPaymentWithZeroCommissionDoesNotCreditCommission() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, BigDecimal.ZERO);

        handler.handle(success());

        verify(wallet, never()).creditAgentCommission(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void failedPaymentReleasesFundsAndDoesNotCreditCommission() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, new BigDecimal("3.25"));

        handler.handle(failure());

        verify(wallet).releaseHeldFunds(REFERENCE);
        verify(wallet, never()).captureHeldFunds(REFERENCE);
        verify(wallet, never()).creditAgentCommission(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
        assertThat(handler.status()).isEqualTo("Refunded");
    }

    @Test
    void rejectedPaymentIsNotOverwrittenOrMovedToWalletOperations() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "Rejected", null, null);

        handler.handle(failure());

        verify(wallet, never()).releaseHeldFunds(REFERENCE);
        verify(wallet, never()).captureHeldFunds(REFERENCE);
        assertThat(handler.status()).isEqualTo("Rejected");
    }

    @Test
    void unknownPaymentKeepsFundsHeld() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, new BigDecimal("3.25"));

        handler.handle(unknown());

        verify(wallet, never()).releaseHeldFunds(REFERENCE);
        verify(wallet, never()).captureHeldFunds(REFERENCE);
        verify(wallet, never()).creditAgentCommission(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
        assertThat(handler.status()).isEqualTo("Unknown");
    }

    @Test
    void duplicateSuccessDoesNotDoubleCaptureOrCredit() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "Unknown", 42L, new BigDecimal("3.25"));

        handler.handle(success());
        handler.handle(success());

        verify(wallet).captureHeldFunds(REFERENCE);
        verify(wallet).creditAgentCommission(42L, new BigDecimal("3.25"), REFERENCE);
    }

    @Test
    void duplicateFailureDoesNotDoubleRelease() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", null, null);

        handler.handle(failure());
        handler.handle(failure());

        verify(wallet).releaseHeldFunds(REFERENCE);
    }

    @Test
    void unknownPaymentCanLaterBeResolvedBySuccess() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", null, null);

        handler.handle(unknown());
        handler.handle(success());

        verify(wallet).captureHeldFunds(REFERENCE);
        assertThat(handler.status()).isEqualTo("Completed");
    }

    @Test
    void conflictingResultCannotOverwriteCompletedPayment() {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "Completed", null, null);

        handler.handle(failure());
        handler.handle(unknown());

        verify(wallet, never()).releaseHeldFunds(REFERENCE);
        verify(wallet, never()).captureHeldFunds(REFERENCE);
        assertThat(handler.status()).isEqualTo("Completed");
    }

    @Test
    void walletOperationFailurePreventsCommissionCredit() {
        WalletService wallet = mock(WalletService.class);
        doThrow(new IllegalStateException("capture failed"))
                .when(wallet).captureHeldFunds(REFERENCE);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, new BigDecimal("3.25"));

        assertThatThrownBy(() -> handler.handle(success()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("capture failed");
        verify(wallet, never()).creditAgentCommission(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void missingAndInvalidResultsAreRejectedConsistently() {
        WalletService wallet = mock(WalletService.class);
        TestHandler missing = new TestHandler(wallet, null);

        assertThatThrownBy(() -> missing.handle(success()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Payment reference was not found");
        assertThatThrownBy(() -> missing.handle(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Payment result is required");
        assertThatThrownBy(() -> missing.handle(new PaymentResult(
                " ", null, BillerOutcome.SUCCESS, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Payment reference is required");
    }

    @Test
    void concurrentDuplicateSuccessCausesOnlyOneCaptureAndCommission() throws Exception {
        WalletService wallet = mock(WalletService.class);
        TestHandler handler = handler(wallet, "SentToBiller", 42L, new BigDecimal("3.25"));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                await(start);
                handler.handle(success());
            });
            Future<?> second = executor.submit(() -> {
                await(start);
                handler.handle(success());
            });
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        verify(wallet).captureHeldFunds(REFERENCE);
        verify(wallet).creditAgentCommission(42L, new BigDecimal("3.25"), REFERENCE);
    }

    private static TestHandler handler(
            WalletService wallet, String status, Long agentAccountId, BigDecimal commissionAmount) {
        return new TestHandler(wallet, new JdbcPaymentResultHandler.PaymentSnapshot(
                REFERENCE, 100L, agentAccountId, commissionAmount, status));
    }

    private static PaymentResult success() {
        return new PaymentResult(REFERENCE, "EVT-1", BillerOutcome.SUCCESS,
                "BILLER-1", null, "Completed");
    }

    private static PaymentResult failure() {
        return new PaymentResult(REFERENCE, "EVT-2", BillerOutcome.FAILED,
                "BILLER-2", "BILLER_REJECTED", "Insufficient biller funds");
    }

    private static PaymentResult unknown() {
        return new PaymentResult(REFERENCE, "EVT-3", BillerOutcome.UNKNOWN,
                null, null, "Outcome uncertain");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static class TestHandler extends JdbcPaymentResultHandler {

        private volatile JdbcPaymentResultHandler.PaymentSnapshot snapshot;
        private final AtomicInteger completedTransitions = new AtomicInteger();
        private final AtomicInteger failedTransitions = new AtomicInteger();

        TestHandler(WalletService wallet, JdbcPaymentResultHandler.PaymentSnapshot snapshot) {
            super(mock(org.springframework.jdbc.core.JdbcTemplate.class), wallet, CLOCK);
            this.snapshot = snapshot;
        }

        @Override
        protected Optional<JdbcPaymentResultHandler.PaymentSnapshot> findPayment(String paymentReference) {
            return snapshot == null || !REFERENCE.equals(paymentReference)
                    ? Optional.empty()
                    : Optional.of(snapshot);
        }

        @Override
        protected int transitionCompleted(String paymentReference, LocalDateTime now) {
            synchronized (this) {
                if (!"SentToBiller".equals(snapshot.currentStatus())
                        && !"Unknown".equals(snapshot.currentStatus())) {
                    return 0;
                }
                snapshot = new JdbcPaymentResultHandler.PaymentSnapshot(
                        REFERENCE, snapshot.paymentId(), snapshot.agentAccountId(),
                        snapshot.commissionAmount(), "Completed");
                return completedTransitions.incrementAndGet();
            }
        }

        @Override
        protected int transitionCompleted(String paymentReference, LocalDateTime now, String reason) {
            return transitionCompleted(paymentReference, now);
        }

        @Override
        protected int transitionFailed(String paymentReference, String failureReason, LocalDateTime now) {
            synchronized (this) {
                if (!"SentToBiller".equals(snapshot.currentStatus())
                        && !"Unknown".equals(snapshot.currentStatus())) {
                    return 0;
                }
                snapshot = new JdbcPaymentResultHandler.PaymentSnapshot(
                        REFERENCE, snapshot.paymentId(), snapshot.agentAccountId(),
                        snapshot.commissionAmount(), "Failed");
                return failedTransitions.incrementAndGet();
            }
        }

        @Override
        protected int transitionUnknown(String paymentReference, LocalDateTime now) {
            synchronized (this) {
                if (!"SentToBiller".equals(snapshot.currentStatus())) {
                    return 0;
                }
                snapshot = new JdbcPaymentResultHandler.PaymentSnapshot(
                        REFERENCE, snapshot.paymentId(), snapshot.agentAccountId(),
                        snapshot.commissionAmount(), "Unknown");
                return 1;
            }
        }

        @Override
        protected int transitionUnknown(String paymentReference, LocalDateTime now, String reason) {
            return transitionUnknown(paymentReference, now);
        }

        @Override
        protected int transitionRefunded(String paymentReference, String reason, LocalDateTime now) {
            synchronized (this) {
                if (!"Failed".equals(snapshot.currentStatus())) {
                    return 0;
                }
                snapshot = new JdbcPaymentResultHandler.PaymentSnapshot(
                        REFERENCE, snapshot.paymentId(), snapshot.agentAccountId(),
                        snapshot.commissionAmount(), "Refunded");
                return 1;
            }
        }

        String status() {
            return snapshot.currentStatus();
        }
    }
}
