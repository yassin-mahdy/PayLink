package com.paylink.paylink.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.paylink.accounts.Account;
import com.paylink.paylink.accounts.AccountRepository;
import com.paylink.paylink.audit.persistence.AuditLogRepository;
import com.paylink.paylink.wallet.api.CompletedAgentPayment;
import com.paylink.paylink.wallet.api.CompletedAgentPaymentResolver;
import com.paylink.paylink.wallet.api.PaymentReferenceResolver;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class WalletServiceTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private WalletHoldRepository holdRepository;

    @Autowired
    private WalletLedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private WalletBalanceService balanceService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private PaymentReferenceResolver paymentReferenceResolver;

    @Test
    void holdMovesAvailableFundsIntoHeldAndUsesPairedSignedLedgerEntries() {
        Wallet wallet = walletWithFunds("100.00");

        walletService.holdFunds(wallet.getId(), new BigDecimal("35.25"), "PAY-HOLD-1");

        assertBalance(wallet, "64.75", "35.25");
        WalletHold hold = holdRepository.findByPaymentId(paymentId("PAY-HOLD-1")).orElseThrow();
        assertThat(hold.getHoldStatus()).isEqualTo("ACTIVE");
        assertThat(hold.getAmount()).isEqualByComparingTo("35.25");
        List<WalletLedgerEntry> entries = entriesFor(wallet);
        assertThat(entries).filteredOn(entry -> "HOLD".equals(entry.getEntryType()))
                .extracting(WalletLedgerEntry::getBalanceBucket, WalletLedgerEntry::getAmount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("AVAILABLE", new BigDecimal("-35.25")),
                        org.assertj.core.groups.Tuple.tuple("HELD", new BigDecimal("35.25")));
        List<WalletLedgerEntry> holdEntries = entries.stream()
                .filter(entry -> "HOLD".equals(entry.getEntryType()))
                .toList();
        assertThat(holdEntries).hasSize(2);
        assertThat(holdEntries)
                .extracting(WalletLedgerEntry::getEntryGroupId)
                .containsOnly(holdEntries.get(0).getEntryGroupId());
        assertThat(entries).filteredOn(entry -> "HOLD".equals(entry.getEntryType()))
                .extracting(WalletLedgerEntry::getEntryGroupId)
                .hasSize(2);
    }

    @Test
    void captureConsumesHeldFundsWithoutRestoringAvailableBalance() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("40.00"), "PAY-CAPTURE-1");
        List<Long> originalEntryIds = entriesFor(wallet).stream().map(WalletLedgerEntry::getId).toList();

        walletService.captureHeldFunds("PAY-CAPTURE-1");

        assertBalance(wallet, "60.00", "0.00");
        assertThat(holdRepository.findByPaymentId(paymentId("PAY-CAPTURE-1")).orElseThrow().getHoldStatus())
                .isEqualTo("CAPTURED");
        assertThat(entriesFor(wallet)).filteredOn(entry -> "CAPTURE".equals(entry.getEntryType()))
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.getBalanceBucket()).isEqualTo("HELD");
                    assertThat(entry.getAmount()).isEqualByComparingTo("-40.00");
                });
        assertThat(entriesFor(wallet)).extracting(WalletLedgerEntry::getId).containsAll(originalEntryIds);
    }

    @Test
    void releaseRestoresFundsAndConservesTotalWalletValue() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("40.00"), "PAY-RELEASE-1");

        walletService.releaseHeldFunds("PAY-RELEASE-1");

        assertBalance(wallet, "100.00", "0.00");
        assertThat(holdRepository.findByPaymentId(paymentId("PAY-RELEASE-1")).orElseThrow().getHoldStatus())
                .isEqualTo("RELEASED");
        assertThat(entriesFor(wallet)).filteredOn(entry -> "RELEASE".equals(entry.getEntryType()))
                .extracting(WalletLedgerEntry::getBalanceBucket, WalletLedgerEntry::getAmount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("HELD", new BigDecimal("-40.00")),
                        org.assertj.core.groups.Tuple.tuple("AVAILABLE", new BigDecimal("40.00")));
    }

    @Test
    void refundCreditsCapturedAmountWithACompensatingEntryOnly() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("30.00"), "PAY-REFUND-1");
        walletService.captureHeldFunds("PAY-REFUND-1");
        List<WalletLedgerEntry> historyBeforeRefund = entriesFor(wallet);

        walletService.refundCapturedFunds("PAY-REFUND-1");

        assertBalance(wallet, "100.00", "0.00");
        assertThat(holdRepository.findByPaymentId(paymentId("PAY-REFUND-1")).orElseThrow().getHoldStatus())
                .isEqualTo("CAPTURED");
        assertThat(entriesFor(wallet)).hasSize(historyBeforeRefund.size() + 1);
        assertThat(entriesFor(wallet)).filteredOn(entry -> "REFUND".equals(entry.getEntryType()))
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.getBalanceBucket()).isEqualTo("AVAILABLE");
                    assertThat(entry.getAmount()).isEqualByComparingTo("30.00");
                    assertThat(entry.getPaymentId()).isEqualTo(paymentId("PAY-REFUND-1"));
                });
        assertThat(entriesFor(wallet)).extracting(WalletLedgerEntry::getId)
                .containsAll(historyBeforeRefund.stream().map(WalletLedgerEntry::getId).toList());
    }

    @Test
    void repeatedFundingReferenceDoesNotCreditTwiceAndConflictingReuseFails() {
        Wallet wallet = createWallet();
        walletService.fundWallet(wallet.getId(), new BigDecimal("25.00"), "TOPUP-1");

        walletService.fundWallet(wallet.getId(), new BigDecimal("25.00"), "TOPUP-1");

        assertBalance(wallet, "25.00", "0.00");
        assertThat(entriesFor(wallet)).filteredOn(entry -> "TOP_UP".equals(entry.getEntryType())).hasSize(1);
        assertThatThrownBy(() -> walletService.fundWallet(
                wallet.getId(), new BigDecimal("26.00"), "TOPUP-1"))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void repeatedHoldWithSameDetailsDoesNotCreateAdditionalMovements() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-HOLD-DUP");
        int entryCount = entriesFor(wallet).size();

        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-HOLD-DUP");

        assertThat(entriesFor(wallet)).hasSize(entryCount);
        assertBalance(wallet, "80.00", "20.00");
    }

    @Test
    void repeatedHoldWithDifferentAmountIsRejected() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-HOLD-CONFLICT");

        assertThatThrownBy(() -> walletService.holdFunds(
                wallet.getId(), new BigDecimal("21.00"), "PAY-HOLD-CONFLICT"))
                .isInstanceOf(WalletOperationException.class);
        assertBalance(wallet, "80.00", "20.00");
    }

    @Test
    void repeatedCaptureIsIdempotent() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-CAPTURE-DUP");
        walletService.captureHeldFunds("PAY-CAPTURE-DUP");
        int entryCount = entriesFor(wallet).size();

        walletService.captureHeldFunds("PAY-CAPTURE-DUP");

        assertThat(entriesFor(wallet)).hasSize(entryCount);
        assertBalance(wallet, "80.00", "0.00");
    }

    @Test
    void repeatedReleaseIsIdempotent() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-RELEASE-DUP");
        walletService.releaseHeldFunds("PAY-RELEASE-DUP");
        int entryCount = entriesFor(wallet).size();

        walletService.releaseHeldFunds("PAY-RELEASE-DUP");

        assertThat(entriesFor(wallet)).hasSize(entryCount);
        assertBalance(wallet, "100.00", "0.00");
    }

    @Test
    void repeatedRefundIsIdempotent() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("20.00"), "PAY-REFUND-DUP");
        walletService.captureHeldFunds("PAY-REFUND-DUP");
        walletService.refundCapturedFunds("PAY-REFUND-DUP");
        int entryCount = entriesFor(wallet).size();

        walletService.refundCapturedFunds("PAY-REFUND-DUP");

        assertThat(entriesFor(wallet)).hasSize(entryCount);
        assertBalance(wallet, "100.00", "0.00");
    }

    @Test
    void insufficientFundsDoesNotCreateAHoldOrNegativeAvailableBalance() {
        Wallet wallet = walletWithFunds("10.00");

        assertThatThrownBy(() -> walletService.holdFunds(
                wallet.getId(), new BigDecimal("10.01"), "PAY-INSUFFICIENT"))
                .isInstanceOf(WalletOperationException.class);

        assertBalance(wallet, "10.00", "0.00");
        assertThat(holdRepository.findByPaymentId(paymentId("PAY-INSUFFICIENT"))).isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentHoldsCannotOverspendWallet() throws Exception {
        Wallet wallet = walletWithFunds("100.00");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Optional<WalletOperationException.Reason>> first = executor.submit(() -> attemptConcurrentHold(
                    wallet.getId(), "75.00", "PAY-CONCURRENT-1", ready, start));
            Future<Optional<WalletOperationException.Reason>> second = executor.submit(() -> attemptConcurrentHold(
                    wallet.getId(), "75.00", "PAY-CONCURRENT-2", ready, start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(
                            Optional.empty(), Optional.of(WalletOperationException.Reason.INSUFFICIENT_FUNDS));
            assertBalance(wallet, "25.00", "75.00");
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void nonexistentWalletIsRejected() {
        assertThatThrownBy(() -> walletService.holdFunds(999999999L, BigDecimal.ONE, "PAY-NO-WALLET"))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void invalidAmountsAndReferencesAreRejected() {
        Wallet wallet = createWallet();

        assertThatThrownBy(() -> walletService.holdFunds(wallet.getId(), BigDecimal.ZERO, "PAY-ZERO"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.holdFunds(wallet.getId(), new BigDecimal("-1.00"), "PAY-NEG"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.holdFunds(wallet.getId(), null, "PAY-NULL"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.holdFunds(
                wallet.getId(), new BigDecimal("1.001"), "PAY-PRECISION"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.holdFunds(wallet.getId(), BigDecimal.ONE, " "))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.fundWallet(wallet.getId(), BigDecimal.ONE, " "))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void missingPaymentReferencesAndMissingHoldsAreRejected() {
        Wallet wallet = createWallet();

        assertThatThrownBy(() -> walletService.holdFunds(
                wallet.getId(), BigDecimal.ONE, "MISSING-PAYMENT"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.captureHeldFunds("MISSING-HOLD"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.releaseHeldFunds("MISSING-HOLD"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.refundCapturedFunds("MISSING-HOLD"))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void captureOfReleasedHoldAndReleaseOfCapturedHoldAreRejected() {
        Wallet releasedWallet = walletWithFunds("50.00");
        walletService.holdFunds(releasedWallet.getId(), new BigDecimal("10.00"), "PAY-RELEASED");
        walletService.releaseHeldFunds("PAY-RELEASED");

        assertThatThrownBy(() -> walletService.captureHeldFunds("PAY-RELEASED"))
                .isInstanceOf(WalletOperationException.class);

        Wallet capturedWallet = walletWithFunds("50.00");
        walletService.holdFunds(capturedWallet.getId(), new BigDecimal("10.00"), "PAY-CAPTURED");
        walletService.captureHeldFunds("PAY-CAPTURED");

        assertThatThrownBy(() -> walletService.releaseHeldFunds("PAY-CAPTURED"))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void refundOfUncapturedPaymentIsRejected() {
        Wallet wallet = walletWithFunds("50.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("10.00"), "PAY-UNCAPTURED");

        assertThatThrownBy(() -> walletService.refundCapturedFunds("PAY-UNCAPTURED"))
                .isInstanceOf(WalletOperationException.class);
        assertBalance(wallet, "40.00", "10.00");
    }

    @Test
    void agentCommissionCreditsTheAgentWalletAndIsAuditedAgainstThePayment() {
        Wallet agentWallet = createWallet("AGENT");
        Wallet customerWallet = createWallet("CUSTOMER");
        String paymentReference = "PAY-COMMISSION";
        registerCompletedAgentPayment(paymentReference, agentWallet.getAccount().getId());

        walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), new BigDecimal("1.00"), paymentReference);

        assertBalance(agentWallet, "1.00", "0.00");
        assertBalance(customerWallet, "0.00", "0.00");
        WalletLedgerEntry entry = entriesFor(agentWallet).stream()
                .filter(item -> "AGENT_COMMISSION".equals(item.getEntryType()))
                .findFirst()
                .orElseThrow();
        assertThat(entry.getBalanceBucket()).isEqualTo("AVAILABLE");
        assertThat(entry.getAmount()).isEqualByComparingTo("1.00");
        assertThat(entry.getPaymentId()).isEqualTo(paymentId(paymentReference));
        assertThat(auditLogRepository.findById(entry.getAuditId())).isPresent();
    }

    @Test
    void repeatedCommissionIsIdempotentAndConflictingRetriesAreRejected() {
        Wallet agentWallet = createWallet("AGENT");
        String paymentReference = "PAY-COMMISSION-DUP";
        registerCompletedAgentPayment(paymentReference, agentWallet.getAccount().getId());

        walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), new BigDecimal("1.00"), paymentReference);
        walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), new BigDecimal("1.00"), paymentReference);

        assertThat(entriesFor(agentWallet)).filteredOn(entry -> "AGENT_COMMISSION".equals(entry.getEntryType()))
                .hasSize(1);
        assertThatThrownBy(() -> walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), new BigDecimal("1.01"), paymentReference))
                .isInstanceOf(WalletOperationException.class);

        Wallet differentAgentWallet = createWallet("AGENT");
        assertThatThrownBy(() -> walletService.creditAgentCommission(
                differentAgentWallet.getAccount().getId(), new BigDecimal("1.00"), paymentReference))
                .isInstanceOf(WalletOperationException.class);
        assertBalance(agentWallet, "1.00", "0.00");
        assertBalance(differentAgentWallet, "0.00", "0.00");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentCommissionRequestsCreditOnlyOnce() throws Exception {
        Wallet agentWallet = createWallet("AGENT");
        Long agentAccountId = agentWallet.getAccount().getId();
        String paymentReference = "PAY-COMMISSION-CONCURRENT";
        registerCompletedAgentPayment(paymentReference, agentAccountId);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> first = executor.submit(() -> awaitCommissionCredit(
                    agentAccountId, paymentReference, ready, start));
            Future<?> second = executor.submit(() -> awaitCommissionCredit(
                    agentAccountId, paymentReference, ready, start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);

            assertThat(entriesFor(agentWallet)).filteredOn(entry -> "AGENT_COMMISSION".equals(entry.getEntryType()))
                    .hasSize(1);
            assertBalance(agentWallet, "1.00", "0.00");
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void commissionRequiresAnAgentAccountAndPositiveAmount() {
        Wallet customerWallet = createWallet("CUSTOMER");
        Wallet agentWallet = createWallet("AGENT");
        registerCompletedAgentPayment("PAY-NON-AGENT", customerWallet.getAccount().getId());

        assertThatThrownBy(() -> walletService.creditAgentCommission(
                customerWallet.getAccount().getId(), BigDecimal.ONE, "PAY-NON-AGENT"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), BigDecimal.ZERO, "PAY-ZERO-COMMISSION"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), new BigDecimal("-0.01"), "PAY-NEG-COMMISSION"))
                .isInstanceOf(WalletOperationException.class);
        assertThatThrownBy(() -> walletService.creditAgentCommission(
                agentWallet.getAccount().getId(), BigDecimal.ONE, "PAY-NOT-COMPLETED"))
                .isInstanceOf(WalletOperationException.class);
    }

    @Test
    void releaseAndCaptureDoNotChangePreviouslyWrittenLedgerEntries() {
        Wallet wallet = walletWithFunds("100.00");
        walletService.holdFunds(wallet.getId(), new BigDecimal("15.00"), "PAY-HISTORY");
        List<LedgerSnapshot> before = snapshots(entriesFor(wallet));

        walletService.releaseHeldFunds("PAY-HISTORY");

        assertThat(snapshots(entriesFor(wallet))).containsAll(before);
    }

    private Wallet walletWithFunds(String initialAmount) {
        Wallet wallet = createWallet();
        walletService.fundWallet(wallet.getId(), new BigDecimal(initialAmount), "INITIAL-" + UUID.randomUUID());
        return wallet;
    }

    private Wallet createWallet() {
        return createWallet("CUSTOMER");
    }

    private Wallet createWallet(String accountType) {
        Account account = accountRepository.save(
                new Account(accountType, "BASIC", "ACTIVE", LocalDateTime.now()));
        return walletRepository.save(new Wallet(account, "EGP", LocalDateTime.now()));
    }

    private void assertBalance(Wallet wallet, String available, String held) {
        WalletBalance balance = balanceService.calculateBalance(wallet.getId());
        assertThat(balance.availableBalance()).isEqualByComparingTo(available);
        assertThat(balance.heldBalance()).isEqualByComparingTo(held);
        assertThat(balance.availableBalance()).isNotNegative();
        assertThat(balance.heldBalance()).isNotNegative();
    }

    private List<WalletLedgerEntry> entriesFor(Wallet wallet) {
        return ledgerEntryRepository.findByWallet_Id(wallet.getId());
    }

    private static List<LedgerSnapshot> snapshots(List<WalletLedgerEntry> entries) {
        return entries.stream()
                .map(entry -> new LedgerSnapshot(entry.getId(), entry.getBalanceBucket(),
                        entry.getAmount(), entry.getEntryGroupId()))
                .toList();
    }

    private long paymentId(String reference) {
        return paymentReferenceResolver.resolvePaymentId(reference).orElseThrow();
    }

    private void registerCompletedAgentPayment(String reference, Long agentAccountId) {
        long paymentId = paymentId(reference);
        ApplicationTestConfiguration.PAYMENT_AGENT_IDS.put(paymentId, agentAccountId);
    }

    private Optional<WalletOperationException.Reason> attemptConcurrentHold(
            Long walletId, String amount, String reference, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            walletService.holdFunds(walletId, new BigDecimal(amount), reference);
            return Optional.empty();
        } catch (WalletOperationException exception) {
            return Optional.of(exception.getReason());
        }
    }

    private void awaitCommissionCredit(
            Long agentAccountId, String paymentReference, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            start.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted before concurrent commission credit", exception);
        }
        walletService.creditAgentCommission(agentAccountId, new BigDecimal("1.00"), paymentReference);
    }

    private record LedgerSnapshot(Long id, String bucket, BigDecimal amount, UUID groupId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ApplicationTestConfiguration {

        private static final ConcurrentMap<String, Long> PAYMENT_IDS = new ConcurrentHashMap<>();
        private static final ConcurrentMap<Long, Long> PAYMENT_AGENT_IDS = new ConcurrentHashMap<>();
        private static final AtomicLong NEXT_PAYMENT_ID = new AtomicLong(1000);

        @Bean
        @Primary
        PaymentReferenceResolver paymentReferenceResolver() {
            return reference -> reference.startsWith("MISSING")
                    ? Optional.empty()
                    : Optional.of(PAYMENT_IDS.computeIfAbsent(reference, ignored -> NEXT_PAYMENT_ID.getAndIncrement()));
        }

        @Bean
        @Primary
        CompletedAgentPaymentResolver completedAgentPaymentResolver() {
            return reference -> {
                if (reference.startsWith("MISSING")) {
                    return Optional.empty();
                }
                Long paymentId = PAYMENT_IDS.computeIfAbsent(
                        reference, ignored -> NEXT_PAYMENT_ID.getAndIncrement());
                Long agentAccountId = PAYMENT_AGENT_IDS.get(paymentId);
                return agentAccountId == null
                        ? Optional.empty()
                        : Optional.of(new CompletedAgentPayment(paymentId, agentAccountId));
            };
        }
    }
}
