package com.paylink.paylink.wallet;

import com.paylink.paylink.audit.api.AuditLogWriter;
import com.paylink.paylink.wallet.api.CompletedAgentPayment;
import com.paylink.paylink.wallet.api.CompletedAgentPaymentResolver;
import com.paylink.paylink.wallet.api.PaymentReferenceResolver;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletServiceImpl implements WalletService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999999.99");
    private static final int PAYMENT_REFERENCE_MAX_LENGTH = 80;
    private static final int FUNDING_REFERENCE_MAX_LENGTH = 120;
    private static final String ACTIVE = "ACTIVE";
    private static final String CAPTURED = "CAPTURED";
    private static final String RELEASED = "RELEASED";
    private static final String TOP_UP = "TOP_UP";
    private static final String REFUND = "REFUND";
    private static final String AGENT_COMMISSION = "AGENT_COMMISSION";
    private static final String WALLET_TOP_UP_ACTION = "WALLET_TOP_UP";
    private static final String WALLET_AGENT_COMMISSION_ACTION = "WALLET_AGENT_COMMISSION";

    private final WalletRepository walletRepository;
    private final WalletHoldRepository holdRepository;
    private final WalletLedgerEntryRepository ledgerEntryRepository;
    private final WalletBalanceService balanceService;
    private final PaymentReferenceResolver paymentReferenceResolver;
    private final CompletedAgentPaymentResolver completedAgentPaymentResolver;
    private final AuditLogWriter auditLogWriter;

    public WalletServiceImpl(
            WalletRepository walletRepository,
            WalletHoldRepository holdRepository,
            WalletLedgerEntryRepository ledgerEntryRepository,
            WalletBalanceService balanceService,
            PaymentReferenceResolver paymentReferenceResolver,
            CompletedAgentPaymentResolver completedAgentPaymentResolver,
            AuditLogWriter auditLogWriter) {
        this.walletRepository = walletRepository;
        this.holdRepository = holdRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.balanceService = balanceService;
        this.paymentReferenceResolver = paymentReferenceResolver;
        this.completedAgentPaymentResolver = completedAgentPaymentResolver;
        this.auditLogWriter = auditLogWriter;
    }

    @Override
    @Transactional
    public void holdFunds(Long walletId, BigDecimal amount, String paymentReference) {
        validateWalletId(walletId);
        BigDecimal normalizedAmount = validateAmount(amount);
        validateReference(paymentReference, PAYMENT_REFERENCE_MAX_LENGTH, "payment reference");
        long paymentId = resolvePaymentId(paymentReference);

        Wallet wallet = lockWallet(walletId);
        Optional<WalletHold> existing = holdRepository.findByPaymentIdForUpdate(paymentId);
        if (existing.isPresent()) {
            WalletHold hold = existing.get();
            if (hold.getWallet().getId().equals(walletId)
                    && hold.getAmount().compareTo(normalizedAmount) == 0
                    && ACTIVE.equals(hold.getHoldStatus())) {
                return;
            }
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "Payment already has a hold with different details or a final state");
        }

        WalletBalance balance = balanceService.calculateBalance(walletId);
        if (balance.availableBalance().compareTo(normalizedAmount) < 0) {
            throw operationError(WalletOperationException.Reason.INSUFFICIENT_FUNDS,
                    "Wallet does not have sufficient available funds");
        }

        WalletHold hold = new WalletHold(wallet, paymentId, normalizedAmount, ACTIVE,
                java.time.LocalDateTime.now(), null);
        try {
            holdRepository.saveAndFlush(hold);
        } catch (DataIntegrityViolationException exception) {
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "Payment already has a wallet hold", exception);
        }

        UUID entryGroupId = UUID.randomUUID();
        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_HOLD",
                "Reserve funds for payment", entryGroupId, "AVAILABLE", normalizedAmount.negate(), "HOLD");
        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_HOLD",
                "Move reserved funds to held balance", entryGroupId, "HELD", normalizedAmount, "HOLD");
    }

    @Override
    @Transactional
    public void captureHeldFunds(String paymentReference) {
        long paymentId = resolvePaymentId(paymentReference);
        WalletHold observedHold = findHold(paymentId);
        Wallet wallet = lockWallet(observedHold.getWallet().getId());
        WalletHold hold = lockHold(paymentId);

        if (CAPTURED.equals(hold.getHoldStatus())) {
            return;
        }
        requireActive(hold);

        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_CAPTURE",
                "Capture held funds for completed payment", UUID.randomUUID(), "HELD",
                hold.getAmount().negate(), "CAPTURE");
        hold.setHoldStatus(CAPTURED);
        hold.setResolvedAt(java.time.LocalDateTime.now());
        holdRepository.saveAndFlush(hold);
    }

    @Override
    @Transactional
    public void releaseHeldFunds(String paymentReference) {
        long paymentId = resolvePaymentId(paymentReference);
        WalletHold observedHold = findHold(paymentId);
        Wallet wallet = lockWallet(observedHold.getWallet().getId());
        WalletHold hold = lockHold(paymentId);

        if (RELEASED.equals(hold.getHoldStatus())) {
            return;
        }
        requireActive(hold);

        UUID entryGroupId = UUID.randomUUID();
        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_RELEASE",
                "Release reserved funds after unsuccessful payment", entryGroupId,
                "HELD", hold.getAmount().negate(), "RELEASE");
        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_RELEASE",
                "Return released funds to available balance", entryGroupId,
                "AVAILABLE", hold.getAmount(), "RELEASE");
        hold.setHoldStatus(RELEASED);
        hold.setResolvedAt(java.time.LocalDateTime.now());
        holdRepository.saveAndFlush(hold);
    }

    @Override
    @Transactional
    public void refundCapturedFunds(String paymentReference) {
        long paymentId = resolvePaymentId(paymentReference);
        WalletHold observedHold = findHold(paymentId);
        Wallet wallet = lockWallet(observedHold.getWallet().getId());
        WalletHold hold = lockHold(paymentId);

        Optional<WalletLedgerEntry> priorRefund = ledgerEntryRepository.findByPaymentIdAndEntryType(paymentId, REFUND);
        if (priorRefund.isPresent()) {
            WalletLedgerEntry refund = priorRefund.get();
            if (refund.getWallet().getId().equals(wallet.getId())
                    && refund.getAmount().compareTo(hold.getAmount()) == 0) {
                return;
            }
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "Payment already has a refund with conflicting details");
        }
        if (!CAPTURED.equals(hold.getHoldStatus())) {
            throw operationError(WalletOperationException.Reason.INVALID_HOLD_STATE,
                    "Only captured funds can be refunded");
        }

        addLedgerEntry(wallet, paymentId, paymentReference, "WALLET_REFUND",
                "Refund previously captured funds to available balance", UUID.randomUUID(),
                "AVAILABLE", hold.getAmount(), REFUND);
    }

    @Override
    @Transactional
    public void fundWallet(Long walletId, BigDecimal amount, String externalReference) {
        validateWalletId(walletId);
        BigDecimal normalizedAmount = validateAmount(amount);
        validateReference(externalReference, FUNDING_REFERENCE_MAX_LENGTH, "funding reference");
        Wallet wallet = lockWallet(walletId);

        Optional<Long> existingAuditId = auditLogWriter.findAuditId(WALLET_TOP_UP_ACTION, externalReference);
        if (existingAuditId.isPresent()) {
            WalletLedgerEntry existingEntry = ledgerEntryRepository.findByAuditId(existingAuditId.get())
                    .orElseThrow(() -> operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                            "Funding reference exists without its ledger entry"));
            if (existingEntry.getWallet().getId().equals(walletId)
                    && existingEntry.getAmount().compareTo(normalizedAmount) == 0
                    && TOP_UP.equals(existingEntry.getEntryType())) {
                return;
            }
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "Funding reference was already used with different details");
        }

        addLedgerEntry(wallet, null, externalReference, WALLET_TOP_UP_ACTION,
                "Wallet funding received", UUID.randomUUID(), "AVAILABLE", normalizedAmount, TOP_UP);
    }

    @Override
    @Transactional
    public void creditAgentCommission(Long agentAccountId, BigDecimal amount, String paymentReference) {
        if (agentAccountId == null || agentAccountId <= 0) {
            throw operationError(WalletOperationException.Reason.INVALID_AGENT_ACCOUNT,
                    "Agent account ID must be a positive value");
        }
        BigDecimal normalizedAmount = validateAmount(amount);
        validateReference(paymentReference, PAYMENT_REFERENCE_MAX_LENGTH, "payment reference");
        CompletedAgentPayment completedPayment = completedAgentPaymentResolver
                .resolveCompletedAgentPayment(paymentReference)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.PAYMENT_NOT_COMPLETED,
                        "Commission can only be credited for a completed agent payment"));
        if (!Objects.equals(completedPayment.agentAccountId(), agentAccountId)) {
            throw operationError(WalletOperationException.Reason.INVALID_AGENT_ACCOUNT,
                    "Agent account does not match the completed payment");
        }
        long paymentId = completedPayment.paymentId();

        Wallet agentWallet = walletRepository.findByAccount_Id(agentAccountId)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.WALLET_NOT_FOUND, "Agent account has no wallet"));
        if (!"AGENT".equals(agentWallet.getAccount().getAccountType())) {
            throw operationError(WalletOperationException.Reason.INVALID_AGENT_ACCOUNT,
                    "Commission can only be credited to an AGENT account");
        }
        Wallet wallet = lockWallet(agentWallet.getId());

        Optional<WalletLedgerEntry> previousCommission =
                ledgerEntryRepository.findByPaymentIdAndEntryType(paymentId, AGENT_COMMISSION);
        if (previousCommission.isPresent()) {
            WalletLedgerEntry previous = previousCommission.get();
            if (previous.getWallet().getId().equals(wallet.getId())
                    && previous.getAmount().compareTo(normalizedAmount) == 0
                    && "AVAILABLE".equals(previous.getBalanceBucket())) {
                return;
            }
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "Payment already has an agent commission with conflicting details");
        }

        addLedgerEntry(wallet, paymentId, paymentReference, WALLET_AGENT_COMMISSION_ACTION,
                "Agent commission for completed payment", UUID.randomUUID(),
                "AVAILABLE", normalizedAmount, AGENT_COMMISSION);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getAvailableBalance(Long walletId) {
        validateWalletId(walletId);
        if (!walletRepository.existsById(walletId)) {
            throw operationError(WalletOperationException.Reason.WALLET_NOT_FOUND, "Wallet does not exist");
        }
        return balanceService.calculateBalance(walletId).availableBalance();
    }

    private void addLedgerEntry(
            Wallet wallet,
            Long paymentId,
            String targetReference,
            String actionType,
            String reason,
            UUID entryGroupId,
            String bucket,
            BigDecimal amount,
            String entryType) {
        Long auditId;
        try {
            auditId = auditLogWriter.record(paymentId, actionType, "WALLET", targetReference, reason);
            ledgerEntryRepository.saveAndFlush(new WalletLedgerEntry(
                    wallet, paymentId, auditId, entryGroupId, entryType, bucket, amount,
                    java.time.LocalDateTime.now()));
        } catch (DataIntegrityViolationException exception) {
            throw operationError(WalletOperationException.Reason.IDEMPOTENCY_CONFLICT,
                    "A duplicate wallet financial operation was rejected", exception);
        }
    }

    private Wallet lockWallet(Long walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.WALLET_NOT_FOUND, "Wallet does not exist"));
    }

    private WalletHold findHold(long paymentId) {
        return holdRepository.findByPaymentId(paymentId)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.HOLD_NOT_FOUND, "Payment has no wallet hold"));
    }

    private WalletHold lockHold(long paymentId) {
        return holdRepository.findByPaymentIdForUpdate(paymentId)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.HOLD_NOT_FOUND, "Payment has no wallet hold"));
    }

    private long resolvePaymentId(String paymentReference) {
        validateReference(paymentReference, PAYMENT_REFERENCE_MAX_LENGTH, "payment reference");
        return paymentReferenceResolver.resolvePaymentId(paymentReference)
                .orElseThrow(() -> operationError(
                        WalletOperationException.Reason.PAYMENT_NOT_FOUND, "Payment reference was not found"));
    }

    private static BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw operationError(WalletOperationException.Reason.INVALID_AMOUNT,
                    "Amount must be greater than zero");
        }
        BigDecimal normalized;
        try {
            normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw operationError(WalletOperationException.Reason.INVALID_AMOUNT,
                    "Amount cannot have more than two fractional digits", exception);
        }
        if (normalized.compareTo(MAX_AMOUNT) > 0) {
            throw operationError(WalletOperationException.Reason.INVALID_AMOUNT,
                    "Amount exceeds the DECIMAL(19,2) limit");
        }
        return normalized;
    }

    private static void validateWalletId(Long walletId) {
        if (walletId == null || walletId <= 0) {
            throw operationError(WalletOperationException.Reason.INVALID_WALLET_ID,
                    "Wallet ID must be a positive value");
        }
    }

    private static void validateReference(String reference, int maximumLength, String name) {
        if (reference == null || reference.isBlank() || reference.length() > maximumLength) {
            throw operationError(WalletOperationException.Reason.INVALID_REFERENCE,
                    name + " must be non-blank and no longer than " + maximumLength + " characters");
        }
    }

    private static void requireActive(WalletHold hold) {
        if (!ACTIVE.equals(hold.getHoldStatus())) {
            throw operationError(WalletOperationException.Reason.INVALID_HOLD_STATE,
                    "Wallet hold is not active");
        }
    }

    private static WalletOperationException operationError(WalletOperationException.Reason reason, String message) {
        return new WalletOperationException(reason, message);
    }

    private static WalletOperationException operationError(
            WalletOperationException.Reason reason, String message, Throwable cause) {
        return new WalletOperationException(reason, message, cause);
    }
}
