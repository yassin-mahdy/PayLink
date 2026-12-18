package com.paylink.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.paylink.accounts.Account;
import com.paylink.paylink.accounts.AccountRepository;
import com.paylink.paylink.catalog.service.BillerCatalogService;
import com.paylink.paylink.catalog.service.BillerServiceDetails;
import com.paylink.paylink.catalog.service.UnknownBillerServiceException;
import com.paylink.paylink.fees.api.FeeQuote;
import com.paylink.paylink.fees.api.FeeQuoteService;
import com.paylink.paylink.fees.api.FeeResult;
import com.paylink.paylink.integration.adapter.BillerAdapter;
import com.paylink.paylink.integration.adapter.BillerAdapterFactory;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.payments.api.CreatePaymentRequest;
import com.paylink.paylink.payments.api.PaymentRiskCheck;
import com.paylink.paylink.payments.api.PaymentRiskDecision;
import com.paylink.paylink.payments.api.PaymentException;
import com.paylink.paylink.payments.api.PaymentResponse;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import com.paylink.paylink.payments.persistence.JdbcPaymentResultHandler;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.PaymentRecord;
import com.paylink.paylink.wallet.Wallet;
import com.paylink.paylink.wallet.WalletOperationException;
import com.paylink.paylink.wallet.WalletRepository;
import com.paylink.paylink.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class PaymentServiceTest {

    private static final long CUSTOMER_ID = 10L;
    private static final long WALLET_ID = 100L;
    private static final String BILLER_CODE = "WATER";
    private static final String SERVICE_CODE = "DEFAULT";
    private static final String PAYMENT_REFERENCE_PREFIX = "PAY-";
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC);

    private JdbcTemplate jdbcTemplate;
    private PlatformTransactionManager transactionManager;
    private AccountRepository accountRepository;
    private WalletRepository walletRepository;
    private BillerCatalogService billerCatalog;
    private FeeQuoteService feeService;
    private WalletService walletService;
    private BillerAdapter adapter;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:payments_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        jdbcTemplate = new JdbcTemplate(dataSource);
        transactionManager = new DataSourceTransactionManager(dataSource);
        createSchema();

        Account customer = mock(Account.class);
        when(customer.getId()).thenReturn(CUSTOMER_ID);
        when(customer.getAccountType()).thenReturn("CUSTOMER");
        when(customer.getAccountStatus()).thenReturn("ACTIVE");
        Wallet wallet = mock(Wallet.class);
        when(wallet.getId()).thenReturn(WALLET_ID);

        accountRepository = mock(AccountRepository.class);
        when(accountRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        walletRepository = mock(WalletRepository.class);
        when(walletRepository.findByAccount_Id(CUSTOMER_ID)).thenReturn(Optional.of(wallet));
        billerCatalog = mock(BillerCatalogService.class);
        when(billerCatalog.getServiceDetails(BILLER_CODE, SERVICE_CODE))
                .thenReturn(new BillerServiceDetails(
                        BILLER_CODE,
                        SERVICE_CODE,
                        true,
                        List.of("meter"),
                        new BigDecimal("5.00"),
                        new BigDecimal("10000.00")));
        feeService = mock(FeeQuoteService.class);
        when(feeService.calculateFeeQuote(anyString(), anyString(), any(), any()))
                .thenAnswer(invocation -> {
                    BigDecimal amount = invocation.getArgument(2);
                    return new FeeQuote(1L, 1L, new FeeResult(
                            new BigDecimal("2.50"),
                            BigDecimal.ZERO.setScale(2),
                            amount.add(new BigDecimal("2.50"))));
                });
        walletService = mock(WalletService.class);
        adapter = mock(BillerAdapter.class);
        when(adapter.billerCode()).thenReturn(BILLER_CODE);
        when(adapter.pay(any(BillerPaymentRequest.class)))
                .thenReturn(new BillerPaymentResult(BillerOutcome.SUCCESS, "BILLER-TX-1", null, "paid"));
        paymentService = newPaymentService(walletService);
    }

    @Test
    void successfulPaymentHoldsFundsCallsBillerAndCapturesOnCompletion() {
        when(adapter.pay(any(BillerPaymentRequest.class))).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new BillerPaymentResult(BillerOutcome.SUCCESS, "BILLER-TX-1", null, "paid");
        });

        PaymentResponse response = paymentService.pay("KEY-1", request());

        assertThat(response.status()).isEqualTo("Completed");
        assertThat(response.billAmount()).isEqualByComparingTo("100.00");
        assertThat(response.feeAmount()).isEqualByComparingTo("2.50");
        assertThat(response.totalAmount()).isEqualByComparingTo("102.50");
        assertThat(response.paymentReference()).startsWith(PAYMENT_REFERENCE_PREFIX);
        assertThat(statusHistory(response.paymentReference()))
                .containsExactly("Initiated", "FundsHeld", "SentToBiller", "Completed");
        verify(walletService).holdFunds(WALLET_ID, new BigDecimal("102.50"), response.paymentReference());
        verify(walletService).captureHeldFunds(response.paymentReference());
        verify(adapter).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void insufficientBalanceRejectsPaymentWithoutCallingBillerOrKeepingHold() {
        doThrow(new WalletOperationException(
                WalletOperationException.Reason.INSUFFICIENT_FUNDS, "not enough available funds"))
                .when(walletService).holdFunds(anyLong(), any(), anyString());

        PaymentResponse response = paymentService.pay("KEY-INSUFFICIENT", request());

        assertThat(response.status()).isEqualTo("Rejected");
        assertThat(response.failureReason()).isEqualTo("not enough available funds");
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));
        verify(walletService, never()).releaseHeldFunds(anyString());
    }

    @Test
    void unknownBillerIsRejectedBeforePaymentCreation() {
        when(billerCatalog.getServiceDetails(BILLER_CODE, SERVICE_CODE))
                .thenThrow(new UnknownBillerServiceException(BILLER_CODE, SERVICE_CODE));
        assertThatThrownBy(() -> paymentService.pay("KEY-UNKNOWN", request()))
                .isInstanceOf(PaymentException.class);
        assertThat(paymentCount()).isZero();
    }

    @Test
    void missingRequiredFieldIsRejectedBeforePaymentCreation() {
        assertThatThrownBy(() -> paymentService.pay("KEY-MISSING-FIELD", request(Map.of())))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.INVALID_REQUEST));
        assertThat(paymentCount()).isZero();
    }

    @Test
    void fraudRejectionIsPersistedWithoutHoldingFundsOrCallingBiller() {
        Account blockedCustomer = mock(Account.class);
        when(blockedCustomer.getId()).thenReturn(CUSTOMER_ID);
        when(blockedCustomer.getAccountType()).thenReturn("CUSTOMER");
        when(blockedCustomer.getAccountStatus()).thenReturn("BLOCKED");
        accountRepository = mock(AccountRepository.class);
        when(accountRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(blockedCustomer));
        PaymentRiskCheck fraudCheck = mock(PaymentRiskCheck.class);
        when(fraudCheck.checkFraud(any(), any())).thenReturn(
                PaymentRiskDecision.rejected("ACCOUNT_BLOCKED", "Payments are blocked"));
        PaymentService fraudAwareService = newPaymentService(
                walletService,
                new JdbcPaymentResultHandler(jdbcTemplate, walletService),
                fraudCheck);

        PaymentResponse response = fraudAwareService.pay("KEY-FRAUD-REJECTED", request());
        PaymentResponse replay = fraudAwareService.pay("KEY-FRAUD-REJECTED", request());

        assertThat(response.status()).isEqualTo("Rejected");
        assertThat(response.failureReason()).isEqualTo("ACCOUNT_BLOCKED: Payments are blocked");
        assertThat(replay.status()).isEqualTo("Rejected");
        assertThat(replay.idempotentReplay()).isTrue();
        assertThat(paymentCount()).isOne();
        verify(walletService, never()).holdFunds(anyLong(), any(), anyString());
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void unresolvedFraudPolicyFailsClosedBeforeWalletReservation() {
        PaymentRiskCheck fraudCheck = mock(PaymentRiskCheck.class);
        when(fraudCheck.checkFraud(any(), any())).thenReturn(
                PaymentRiskDecision.policyUnavailable("AMB-10 remains unresolved"));
        PaymentService fraudAwareService = newPaymentService(
                walletService,
                new JdbcPaymentResultHandler(jdbcTemplate, walletService),
                fraudCheck);

        assertThatThrownBy(() -> fraudAwareService.pay("KEY-FRAUD-POLICY", request()))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.FRAUD_POLICY_UNCONFIGURED));
        assertThat(paymentCount()).isOne();
        assertThat(paymentStatus("KEY-FRAUD-POLICY")).isEqualTo("Initiated");
        verify(walletService, never()).holdFunds(anyLong(), any(), anyString());
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void repeatedSameKeyAndPayloadReturnsTheExistingResult() {
        PaymentResponse first = paymentService.pay("KEY-REPLAY", request());
        PaymentResponse second = paymentService.pay(
                "KEY-REPLAY",
                request(Map.of("meter", "123", "optional", "same")));

        assertThat(second.paymentReference()).isEqualTo(first.paymentReference());
        assertThat(second.idempotentReplay()).isTrue();
        assertThat(paymentCount()).isOne();
        verify(walletService, times(1)).holdFunds(anyLong(), any(), anyString());
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void sameKeyWithDifferentPayloadIsRejected() {
        paymentService.pay("KEY-CONFLICT", request());

        assertThatThrownBy(() -> paymentService.pay(
                "KEY-CONFLICT",
                new CreatePaymentRequest(
                        CUSTOMER_ID, null, BILLER_CODE, SERVICE_CODE, "customer-ref",
                        new BigDecimal("101.00"), Map.of("meter", "123"))))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.IDEMPOTENCY_CONFLICT));
        assertThat(paymentCount()).isOne();
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOnePaymentHoldAndBillerCall() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch billerEntered = new CountDownLatch(1);
        CountDownLatch allowBillerToReturn = new CountDownLatch(1);
        CountDownLatch duplicateReturned = new CountDownLatch(1);
        AtomicReference<PaymentResponse> inProgressReplay = new AtomicReference<>();
        AtomicInteger billerCalls = new AtomicInteger();
        when(adapter.pay(any(BillerPaymentRequest.class))).thenAnswer(invocation -> {
            billerCalls.incrementAndGet();
            billerEntered.countDown();
            await(allowBillerToReturn);
            return new BillerPaymentResult(BillerOutcome.SUCCESS, "TX", null, "paid");
        });
        try {
            Future<PaymentResponse> first = executor.submit(() -> {
                await(start);
                PaymentResponse response = paymentService.pay("KEY-CONCURRENT", request());
                if (response.idempotentReplay()) {
                    inProgressReplay.set(response);
                    duplicateReturned.countDown();
                }
                return response;
            });
            Future<PaymentResponse> second = executor.submit(() -> {
                await(start);
                PaymentResponse response = paymentService.pay("KEY-CONCURRENT", request());
                if (response.idempotentReplay()) {
                    inProgressReplay.set(response);
                    duplicateReturned.countDown();
                }
                return response;
            });
            start.countDown();

            assertThat(billerEntered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(duplicateReturned.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(inProgressReplay.get().status()).isEqualTo("Unknown");
            allowBillerToReturn.countDown();
            PaymentResponse responseOne = first.get(5, TimeUnit.SECONDS);
            PaymentResponse responseTwo = second.get(5, TimeUnit.SECONDS);

            assertThat(responseOne.paymentReference()).isEqualTo(responseTwo.paymentReference());
            assertThat(paymentCount()).isOne();
            assertThat(billerCalls.get()).isEqualTo(1);
            verify(walletService, times(1)).holdFunds(anyLong(), any(), anyString());
        } finally {
            allowBillerToReturn.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void billerFailureReleasesTheHold() {
        when(adapter.pay(any(BillerPaymentRequest.class)))
                .thenReturn(new BillerPaymentResult(BillerOutcome.FAILED, null, "DECLINED", "declined"));

        PaymentResponse response = paymentService.pay("KEY-FAILED", request());

        assertThat(response.status()).isEqualTo("Refunded");
        assertThat(statusHistory(response.paymentReference()))
                .containsExactly("Initiated", "FundsHeld", "SentToBiller", "Failed", "Refunded");
        verify(walletService).releaseHeldFunds(response.paymentReference());
        verify(walletService, never()).captureHeldFunds(anyString());
    }

    @Test
    void unknownBillerOutcomeRetainsTheHold() {
        when(adapter.pay(any(BillerPaymentRequest.class)))
                .thenReturn(new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "TIMEOUT", "uncertain"));

        PaymentResponse response = paymentService.pay("KEY-UNKNOWN-OUTCOME", request());

        assertThat(response.status()).isEqualTo("Unknown");
        verify(walletService, never()).releaseHeldFunds(anyString());
        verify(walletService, never()).captureHeldFunds(anyString());
    }

    @Test
    void thrownBillerCallBecomesUnknownAndReplayDoesNotCallBillerAgain() {
        when(adapter.pay(any(BillerPaymentRequest.class)))
                .thenThrow(new IllegalStateException("connection timed out"));

        PaymentResponse first = paymentService.pay("KEY-TIMEOUT", request());
        PaymentResponse replay = paymentService.pay("KEY-TIMEOUT", request());

        assertThat(first.status()).isEqualTo("Unknown");
        assertThat(replay.status()).isEqualTo("Unknown");
        assertThat(replay.paymentReference()).isEqualTo(first.paymentReference());
        assertThat(replay.idempotentReplay()).isTrue();
        assertThat(paymentCount()).isOne();
        verify(walletService, times(1)).holdFunds(anyLong(), any(), anyString());
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
        verify(walletService, never()).releaseHeldFunds(anyString());
    }

    @Test
    void unknownPaymentStatusRequeriesAreRecordedAtOneFiveAndFifteenMinuteIntervalsAndStopAfterThree() {
        LocalDateTime unknownSince = LocalDateTime.of(2026, 1, 15, 12, 0);
        jdbcTemplate.update("""
                INSERT INTO payments (
                    customer_account_id, agent_account_id, service_id, fee_rule_id,
                    payment_reference, customer_service_reference, bill_amount, fee_amount,
                    total_amount, commission_amount, current_status, created_at, updated_at
                )
                VALUES (?, NULL, 1, 1, 'PAY-REQUERY', 'customer-ref',
                        100.00, 2.50, 102.50, 0.00, 'Unknown', ?, ?)
                """, CUSTOMER_ID, unknownSince, unknownSince);
        JdbcPaymentStore store = new JdbcPaymentStore(jdbcTemplate);

        assertThat(store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusSeconds(59)))
                .isEmpty();
        JdbcPaymentStore.StatusRequeryClaim first =
                store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(1)).orElseThrow();
        assertThat(first.attemptNumber()).isEqualTo(1);
        store.completeUnknownStatusCheck(first, "UNKNOWN", null, null, unknownSince.plusMinutes(1));
        assertThat(store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(5)))
                .isEmpty();
        JdbcPaymentStore.StatusRequeryClaim second =
                store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(6)).orElseThrow();
        assertThat(second.attemptNumber()).isEqualTo(2);
        store.completeUnknownStatusCheck(second, "UNKNOWN", null, null, unknownSince.plusMinutes(6));
        assertThat(store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(20)))
                .isEmpty();
        JdbcPaymentStore.StatusRequeryClaim third =
                store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(21)).orElseThrow();
        assertThat(third.attemptNumber()).isEqualTo(3);
        store.completeUnknownStatusCheck(third, "UNKNOWN", null, null, unknownSince.plusMinutes(21));
        assertThat(store.claimUnknownStatusCheck("PAY-REQUERY", unknownSince.plusMinutes(40)))
                .isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_attempts WHERE payment_id = "
                        + "(SELECT payment_id FROM payments WHERE payment_reference = 'PAY-REQUERY')",
                Integer.class)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT current_status FROM payments WHERE payment_reference = 'PAY-REQUERY'",
                String.class)).isEqualTo("Unknown");
    }

    @Test
    void abandonedPendingStatusCheckIsReclaimedWithoutConsumingAnotherAttempt() {
        LocalDateTime unknownSince = LocalDateTime.of(2026, 1, 15, 12, 0);
        insertUnknownPayment("PAY-RECLAIM", unknownSince);
        JdbcPaymentStore store = new JdbcPaymentStore(jdbcTemplate);
        LocalDateTime firstRequestAt = unknownSince.plusMinutes(1);

        JdbcPaymentStore.StatusRequeryClaim first =
                store.claimUnknownStatusCheck("PAY-RECLAIM", firstRequestAt).orElseThrow();
        assertThat(store.claimUnknownStatusCheck("PAY-RECLAIM", firstRequestAt.plusSeconds(29)))
                .isEmpty();

        JdbcPaymentStore.StatusRequeryClaim recovered =
                store.claimUnknownStatusCheck("PAY-RECLAIM", firstRequestAt.plusSeconds(30)).orElseThrow();

        assertThat(recovered.attemptNumber()).isEqualTo(first.attemptNumber());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_attempts WHERE payment_id = "
                        + "(SELECT payment_id FROM payments WHERE payment_reference = 'PAY-RECLAIM')",
                Integer.class)).isOne();
        store.completeUnknownStatusCheck(
                recovered, "UNKNOWN", null, "Still uncertain", firstRequestAt.plusSeconds(31));
        assertThat(store.claimUnknownStatusCheck("PAY-RECLAIM", firstRequestAt.plusMinutes(5)))
                .isPresent();
    }

    @Test
    void confirmedStatusResponseIsDurablyAvailableForRecoveryBeforePaymentProcessing() {
        LocalDateTime unknownSince = LocalDateTime.of(2026, 1, 15, 12, 0);
        insertUnknownPayment("PAY-STAGED-RESPONSE", unknownSince);
        JdbcPaymentStore store = new JdbcPaymentStore(jdbcTemplate);
        LocalDateTime requestedAt = unknownSince.plusMinutes(1);
        JdbcPaymentStore.StatusRequeryClaim claim =
                store.claimUnknownStatusCheck("PAY-STAGED-RESPONSE", requestedAt).orElseThrow();

        store.recordConfirmedStatusCheckResponse(
                claim, "SUCCESS", "BILLER-TXN", "OK", "Payment found", requestedAt.plusSeconds(4));

        assertThat(store.claimUnknownStatusCheck(
                "PAY-STAGED-RESPONSE", requestedAt.plusMinutes(5))).isEmpty();
        assertThat(store.findConfirmedStatusChecks())
                .singleElement()
                .satisfies(response -> {
                    assertThat(response.paymentReference()).isEqualTo("PAY-STAGED-RESPONSE");
                    assertThat(response.attemptNumber()).isEqualTo(claim.attemptNumber());
                    assertThat(response.outcome()).isEqualTo("SUCCESS");
                    assertThat(response.billerTransactionReference()).isEqualTo("BILLER-TXN");
                    assertThat(response.responseCode()).isEqualTo("OK");
                    assertThat(response.responseMessage()).isEqualTo("Payment found");
                });
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attempt_outcome FROM payment_attempts WHERE payment_id = "
                        + "(SELECT payment_id FROM payments WHERE "
                        + "payment_reference = 'PAY-STAGED-RESPONSE')",
                String.class)).isEqualTo("RESPONSE_SUCCESS");
    }

    @Test
    void concurrentStatusCheckClaimsCannotClaimTheSameActiveAttempt() throws Exception {
        LocalDateTime unknownSince = LocalDateTime.of(2026, 1, 15, 12, 0);
        insertUnknownPayment("PAY-CONCURRENT-REQUERY", unknownSince);
        JdbcPaymentStore store = new JdbcPaymentStore(jdbcTemplate);
        LocalDateTime requestAt = unknownSince.plusMinutes(1);
        CountDownLatch firstClaimed = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch allowFirstCommit = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Optional<JdbcPaymentStore.StatusRequeryClaim>> first = executor.submit(() ->
                    new TransactionTemplate(transactionManager).execute(status -> {
                        Optional<JdbcPaymentStore.StatusRequeryClaim> claim =
                                store.claimUnknownStatusCheck("PAY-CONCURRENT-REQUERY", requestAt);
                        firstClaimed.countDown();
                        await(allowFirstCommit);
                        return claim;
                    }));
            assertThat(firstClaimed.await(5, TimeUnit.SECONDS)).isTrue();

            Future<Optional<JdbcPaymentStore.StatusRequeryClaim>> second = executor.submit(() -> {
                secondStarted.countDown();
                return new TransactionTemplate(transactionManager).execute(status ->
                        store.claimUnknownStatusCheck("PAY-CONCURRENT-REQUERY", requestAt));
            });
            assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
            allowFirstCommit.countDown();

            assertThat(first.get(5, TimeUnit.SECONDS)).isPresent();
            assertThat(second.get(5, TimeUnit.SECONDS)).isEmpty();
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payment_attempts WHERE payment_id = "
                            + "(SELECT payment_id FROM payments WHERE "
                            + "payment_reference = 'PAY-CONCURRENT-REQUERY')",
                    Integer.class)).isOne();
        } finally {
            allowFirstCommit.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void retryingInitiatedPaymentResumesWalletReservationAndBillerProcessing() {
        doThrow(new IllegalStateException("temporary wallet persistence failure"))
                .doNothing()
                .when(walletService)
                .holdFunds(anyLong(), any(), anyString());

        assertThatThrownBy(() -> paymentService.pay("KEY-INITIATED-RETRY", request()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(paymentStatus("KEY-INITIATED-RETRY")).isEqualTo("Initiated");

        PaymentResponse response = paymentService.pay("KEY-INITIATED-RETRY", request());

        assertThat(response.status()).isEqualTo("Completed");
        assertThat(response.idempotentReplay()).isTrue();
        assertThat(paymentCount()).isOne();
        verify(walletService, times(2)).holdFunds(anyLong(), any(), anyString());
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
    }

    @Test
    void retryingSentToBillerMarksOutcomeUnknownWithoutCallingBillerAgain() {
        PaymentResultHandler failedResultHandler = mock(PaymentResultHandler.class);
        doThrow(new IllegalStateException("result persistence failed"))
                .when(failedResultHandler).handle(any());
        PaymentService interruptedService = newPaymentService(walletService, failedResultHandler);

        assertThatThrownBy(() -> interruptedService.pay("KEY-SENT-RETRY", request()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(paymentStatus("KEY-SENT-RETRY")).isEqualTo("SentToBiller");

        PaymentResponse response = paymentService.pay("KEY-SENT-RETRY", request());

        assertThat(response.status()).isEqualTo("Unknown");
        assertThat(response.idempotentReplay()).isTrue();
        assertThat(paymentCount()).isOne();
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
        verify(walletService, times(1)).holdFunds(anyLong(), any(), anyString());
        verify(walletService, never()).releaseHeldFunds(anyString());
    }

    @Test
    void walletAndStatusChangesRollbackTogetherWhenPaymentTransitionFails() {
        jdbcTemplate.execute("""
                ALTER TABLE payments
                ADD CONSTRAINT CK_test_disallow_funds_held
                CHECK (current_status <> 'FundsHeld')
                """);
        WalletService transactionalWallet = new WalletService() {
            @Override
            public void holdFunds(Long walletId, BigDecimal amount, String paymentReference) {
                jdbcTemplate.update(
                        "INSERT INTO test_wallet_holds (payment_reference, amount) VALUES (?, ?)",
                        paymentReference, amount);
            }

            @Override public void captureHeldFunds(String paymentReference) { }
            @Override public void releaseHeldFunds(String paymentReference) { }
            @Override public void refundCapturedFunds(String paymentReference) { }
            @Override public void fundWallet(Long walletId, BigDecimal amount, String externalReference) { }
            @Override public void creditAgentCommission(Long agentAccountId, BigDecimal amount, String paymentReference) { }
            @Override public BigDecimal getAvailableBalance(Long walletId) { return BigDecimal.ZERO; }
        };
        PaymentService failingTransitionService = newPaymentService(transactionalWallet);

        assertThatThrownBy(() -> failingTransitionService.pay("KEY-DB-ROLLBACK", request()))
                .isInstanceOf(RuntimeException.class);

        assertThat(paymentCount()).isOne();
        assertThat(paymentStatus("KEY-DB-ROLLBACK")).isEqualTo("Initiated");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM test_wallet_holds", Integer.class)).isZero();
        verify(adapter, never()).pay(any(BillerPaymentRequest.class));

        jdbcTemplate.execute("ALTER TABLE payments DROP CONSTRAINT CK_test_disallow_funds_held");
        PaymentResponse retry = failingTransitionService.pay("KEY-DB-ROLLBACK", request());

        assertThat(retry.status()).isEqualTo("Completed");
        assertThat(paymentCount()).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM test_wallet_holds", Integer.class)).isOne();
        verify(adapter, times(1)).pay(any(BillerPaymentRequest.class));
    }

    private PaymentService newPaymentService(WalletService selectedWalletService) {
        return newPaymentService(
                selectedWalletService,
                new JdbcPaymentResultHandler(jdbcTemplate, selectedWalletService),
                null);
    }

    private PaymentService newPaymentService(
            WalletService selectedWalletService, PaymentResultHandler selectedResultHandler) {
        return newPaymentService(selectedWalletService, selectedResultHandler, null);
    }

    private PaymentService newPaymentService(
            WalletService selectedWalletService,
            PaymentResultHandler selectedResultHandler,
            PaymentRiskCheck selectedFraudCheckService) {
            ObjectProvider<PaymentRiskCheck> fraudCheck =
                fraudCheckProvider(selectedFraudCheckService);
        JdbcPaymentStore store = new JdbcPaymentStore(jdbcTemplate);
        return new PaymentService(
                store,
                accountRepository,
                walletRepository,
                billerCatalog,
                feeService,
                selectedWalletService,
                new BillerAdapterFactory(List.of(adapter)),
                selectedResultHandler,
                fraudCheck,
                transactionManager,
                CLOCK);
    }

    private ObjectProvider<PaymentRiskCheck> fraudCheckProvider(PaymentRiskCheck service) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        if (service != null) {
            beanFactory.registerSingleton("fraudCheckService", service);
        }
        return beanFactory.getBeanProvider(PaymentRiskCheck.class);
    }

    private void createSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE accounts (
                    account_id BIGINT PRIMARY KEY
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE billers (
                    biller_id BIGINT PRIMARY KEY,
                    biller_code VARCHAR(40) NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE biller_services (
                    service_id BIGINT PRIMARY KEY,
                    biller_id BIGINT NOT NULL,
                    service_code VARCHAR(40) NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE fee_rules (
                    fee_rule_id BIGINT PRIMARY KEY
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE payments (
                    payment_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    customer_account_id BIGINT NOT NULL,
                    agent_account_id BIGINT NULL,
                    service_id BIGINT NOT NULL,
                    fee_rule_id BIGINT NOT NULL,
                    payment_reference VARCHAR(80) NOT NULL UNIQUE,
                    customer_service_reference VARCHAR(120) NOT NULL,
                    bill_amount DECIMAL(19,2) NOT NULL,
                    fee_amount DECIMAL(19,2) NOT NULL,
                    total_amount DECIMAL(19,2) NOT NULL,
                    commission_amount DECIMAL(19,2) NOT NULL,
                    current_status VARCHAR(16) NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    updated_at TIMESTAMP NOT NULL,
                    completed_at TIMESTAMP NULL,
                    failure_reason VARCHAR(500) NULL,
                    FOREIGN KEY (customer_account_id) REFERENCES accounts(account_id),
                    FOREIGN KEY (service_id) REFERENCES biller_services(service_id),
                    FOREIGN KEY (fee_rule_id) REFERENCES fee_rules(fee_rule_id)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE payment_idempotency_keys (
                    idempotency_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    customer_account_id BIGINT NOT NULL,
                    payment_id BIGINT NOT NULL UNIQUE,
                    idempotency_key VARCHAR(128) NOT NULL,
                    request_fingerprint VARCHAR(128) NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    CONSTRAINT UQ_test_idempotency UNIQUE (customer_account_id, idempotency_key),
                    FOREIGN KEY (customer_account_id) REFERENCES accounts(account_id),
                    FOREIGN KEY (payment_id) REFERENCES payments(payment_id)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE payment_status_history (
                    history_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    payment_id BIGINT NOT NULL,
                    sequence_number INTEGER NOT NULL,
                    from_status VARCHAR(16),
                    to_status VARCHAR(16) NOT NULL,
                    event_source VARCHAR(24) NOT NULL,
                    reason VARCHAR(500),
                    changed_at TIMESTAMP NOT NULL,
                    CONSTRAINT UQ_test_status_history UNIQUE (payment_id, sequence_number)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE payment_attempts (
                    attempt_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    payment_id BIGINT NOT NULL,
                    biller_id BIGINT NOT NULL,
                    attempt_number INTEGER NOT NULL,
                    attempt_kind VARCHAR(16) NOT NULL,
                    request_reference VARCHAR(120),
                    biller_transaction_reference VARCHAR(120),
                    callback_identifier VARCHAR(120),
                    attempt_outcome VARCHAR(20) NOT NULL,
                    response_code VARCHAR(60),
                    response_message VARCHAR(500),
                    requested_at TIMESTAMP NOT NULL,
                    claim_expires_at TIMESTAMP,
                    responded_at TIMESTAMP,
                    CONSTRAINT UQ_test_payment_attempt UNIQUE (payment_id, attempt_number)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE test_wallet_holds (
                    payment_reference VARCHAR(80) PRIMARY KEY,
                    amount DECIMAL(19,2) NOT NULL
                )
                """);
        jdbcTemplate.update("INSERT INTO accounts (account_id) VALUES (?)", CUSTOMER_ID);
        jdbcTemplate.update("INSERT INTO billers (biller_id, biller_code) VALUES (1, ?)", BILLER_CODE);
        jdbcTemplate.update(
                "INSERT INTO biller_services (service_id, biller_id, service_code) VALUES (1, 1, ?)",
                SERVICE_CODE);
        jdbcTemplate.update("INSERT INTO fee_rules (fee_rule_id) VALUES (1)");
    }

    private CreatePaymentRequest request() {
        return request(Map.of("meter", "123", "optional", "same"));
    }

    private CreatePaymentRequest request(Map<String, String> fields) {
        return new CreatePaymentRequest(
                CUSTOMER_ID,
                null,
                BILLER_CODE,
                SERVICE_CODE,
                "customer-ref",
                new BigDecimal("100.00"),
                fields);
    }

    private int paymentCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payments", Integer.class);
    }

    private void insertUnknownPayment(String paymentReference, LocalDateTime unknownSince) {
        jdbcTemplate.update("""
                INSERT INTO payments (
                    customer_account_id, agent_account_id, service_id, fee_rule_id,
                    payment_reference, customer_service_reference, bill_amount, fee_amount,
                    total_amount, commission_amount, current_status, created_at, updated_at
                )
                VALUES (?, NULL, 1, 1, ?, 'customer-ref',
                        100.00, 2.50, 102.50, 0.00, 'Unknown', ?, ?)
                """, CUSTOMER_ID, paymentReference, unknownSince, unknownSince);
    }

    private String paymentStatus(String idempotencyKey) {
        return jdbcTemplate.queryForObject("""
                SELECT p.current_status
                FROM payments p
                JOIN payment_idempotency_keys k ON k.payment_id = p.payment_id
                WHERE k.customer_account_id = ? AND k.idempotency_key = ?
                """, String.class, CUSTOMER_ID, idempotencyKey);
    }

    private List<String> statusHistory(String paymentReference) {
        return jdbcTemplate.query("""
                SELECT h.to_status
                FROM payment_status_history h
                JOIN payments p ON p.payment_id = h.payment_id
                WHERE p.payment_reference = ?
                ORDER BY h.sequence_number
                """,
                (resultSet, rowNumber) -> resultSet.getString("to_status"),
                paymentReference);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted before concurrent payment request", exception);
        }
    }
}
