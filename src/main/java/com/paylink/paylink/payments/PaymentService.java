package com.paylink.paylink.payments;

import com.paylink.paylink.accounts.Account;
import com.paylink.paylink.accounts.AccountRepository;
import com.paylink.paylink.catalog.service.BillerCatalogService;
import com.paylink.paylink.catalog.service.BillerServiceDetails;
import com.paylink.paylink.catalog.service.UnknownBillerServiceException;
import com.paylink.paylink.fees.api.FeeQuote;
import com.paylink.paylink.fees.api.FeeQuoteService;
import com.paylink.paylink.integration.adapter.BillerAdapter;
import com.paylink.paylink.integration.adapter.BillerAdapterFactory;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.payments.api.CreatePaymentRequest;
import com.paylink.paylink.payments.api.FraudCheckContext;
import com.paylink.paylink.payments.api.PaymentException;
import com.paylink.paylink.payments.api.PaymentException.Reason;
import com.paylink.paylink.payments.api.PaymentResponse;
import com.paylink.paylink.payments.api.PaymentRiskDecision;
import com.paylink.paylink.payments.api.PaymentResult;
import com.paylink.paylink.payments.api.PaymentResultHandler;
import com.paylink.paylink.payments.api.PaymentRiskCheck;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.PaymentCreation;
import com.paylink.paylink.payments.persistence.JdbcPaymentStore.PaymentRecord;
import com.paylink.paylink.wallet.Wallet;
import com.paylink.paylink.wallet.WalletOperationException;
import com.paylink.paylink.wallet.WalletRepository;
import com.paylink.paylink.wallet.WalletService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentService {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentService.class);
    private static final int IDEMPOTENCY_KEY_MAX_LENGTH = 128;
    private static final int FAILURE_REASON_MAX_LENGTH = 500;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999999.99");
    private static final String INITIATED = "Initiated";
    private static final String SENT_TO_BILLER = "SentToBiller";

    private final JdbcPaymentStore paymentStore;
    private final AccountRepository accountRepository;
    private final WalletRepository walletRepository;
    private final BillerCatalogService billerCatalog;
    private final FeeQuoteService feeService;
    private final WalletService walletService;
    private final BillerAdapterFactory billerAdapterFactory;
    private final PaymentResultHandler paymentResultHandler;
    private final Optional<PaymentRiskCheck> riskCheck;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public PaymentService(
            JdbcPaymentStore paymentStore,
            AccountRepository accountRepository,
            WalletRepository walletRepository,
            BillerCatalogService billerCatalog,
            FeeQuoteService feeService,
            WalletService walletService,
            BillerAdapterFactory billerAdapterFactory,
            PaymentResultHandler paymentResultHandler,
            ObjectProvider<PaymentRiskCheck> riskCheck,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.paymentStore = paymentStore;
        this.accountRepository = accountRepository;
        this.walletRepository = walletRepository;
        this.billerCatalog = billerCatalog;
        this.feeService = feeService;
        this.walletService = walletService;
        this.billerAdapterFactory = billerAdapterFactory;
        this.paymentResultHandler = paymentResultHandler;
        this.riskCheck = Optional.ofNullable(riskCheck.getIfAvailable());
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public PaymentResponse pay(String idempotencyKey, CreatePaymentRequest request) {
        NormalizedRequest normalized = normalize(idempotencyKey, request);
        Optional<PaymentRecord> previous = paymentStore.findByIdempotencyKey(
                normalized.request().customerAccountId(), normalized.idempotencyKey());
        if (previous.isPresent()) {
            requireMatchingFingerprint(previous.get(), normalized.fingerprint());
            return continuePayment(previous.get(), normalized.request(), true, null, null, null);
        }

        Account customer = requireAccount(normalized.request().customerAccountId(), "CUSTOMER");
        Wallet customerWallet = walletRepository.findByAccount_Id(customer.getId())
                .orElseThrow(() -> new PaymentException(Reason.WALLET_NOT_FOUND,
                        "Customer account has no wallet"));
        if (normalized.request().agentAccountId() != null) {
            Account agent = requireAccount(normalized.request().agentAccountId(), "AGENT");
            walletRepository.findByAccount_Id(agent.getId())
                    .orElseThrow(() -> new PaymentException(Reason.WALLET_NOT_FOUND,
                            "Agent account has no wallet"));
        }

        BillerServiceDetails service;
        try {
            service = billerCatalog.getServiceDetails(
                    normalized.request().billerCode(), normalized.request().serviceCode());
        } catch (UnknownBillerServiceException exception) {
            throw new PaymentException(Reason.UNKNOWN_BILLER, exception.getMessage());
        }
        validateCatalogDetails(service, normalized.request());

        BillerAdapter adapter;
        try {
            adapter = billerAdapterFactory.forBiller(normalized.request().billerCode());
        } catch (IllegalArgumentException exception) {
            throw new PaymentException(Reason.BILLER_ADAPTER_NOT_FOUND, exception.getMessage());
        }

        FeeQuote quote = feeService.calculateFeeQuote(
                normalized.request().billerCode(),
                normalized.request().serviceCode(),
                normalized.request().amount(),
                normalized.request().agentAccountId());
        validateQuote(quote, normalized.request().amount());
        String paymentReference = "PAY-" + UUID.randomUUID();
        PaymentCreation creation = new PaymentCreation(
                customer.getId(),
                normalized.request().agentAccountId(),
                quote.serviceId(),
                quote.feeRuleId(),
                paymentReference,
                normalized.request().customerServiceReference(),
                normalized.request().amount(),
                quote.result().serviceFee(),
                quote.result().finalCustomerAmount(),
                quote.result().agentCommission());
        PaymentRecord payment = createOrResolveIdempotent(creation, normalized);
        boolean replay = !payment.paymentReference().equals(paymentReference);
        requireMatchingFingerprint(payment, normalized.fingerprint());
        return continuePayment(payment, normalized.request(), replay, customerWallet, adapter, customer);
    }

    private PaymentRecord createOrResolveIdempotent(
            PaymentCreation creation, NormalizedRequest request) {
        try {
            transactions.executeWithoutResult(status -> paymentStore.createPayment(
                    creation,
                    request.idempotencyKey(),
                    request.fingerprint(),
                    LocalDateTime.now(clock)));
        } catch (DataIntegrityViolationException exception) {
            return paymentStore.findByIdempotencyKey(
                            request.request().customerAccountId(), request.idempotencyKey())
                    .orElseThrow(() -> exception);
        }
        return paymentStore.findByIdempotencyKey(
                        request.request().customerAccountId(), request.idempotencyKey())
                .orElseThrow(() -> new IllegalStateException(
                        "Created payment could not be reloaded with its idempotency key"));
    }

    private PaymentResponse continuePayment(
            PaymentRecord payment,
            CreatePaymentRequest request,
            boolean replay,
            Wallet knownWallet,
            BillerAdapter knownAdapter,
            Account knownCustomer) {
        if (SENT_TO_BILLER.equals(payment.status())) {
            return markUncertain(payment, true);
        }
        if (!INITIATED.equals(payment.status())) {
            return response(payment, replay);
        }

        Wallet wallet = knownWallet != null
                ? knownWallet
                : walletRepository.findByAccount_Id(payment.customerAccountId())
                        .orElseThrow(() -> new PaymentException(Reason.WALLET_NOT_FOUND,
                                "Customer account has no wallet"));
        Account customer = knownCustomer != null
                ? knownCustomer
                : requireAccount(payment.customerAccountId(), "CUSTOMER");
        BillerAdapter adapter = knownAdapter != null
                ? knownAdapter
                : requireAdapter(payment.billerCode());

        ReservationOutcome reservationOutcome;
        try {
            reservationOutcome = transactions.execute(status -> {
                if (!paymentStore.claimInitiated(payment.paymentReference())) {
                    return ReservationOutcome.NOT_CLAIMED;
                }
                if (riskCheck.isPresent()) {
                    PaymentRiskDecision fraudResult = riskCheck.get().checkFraud(new FraudCheckContext(
                                payment.customerAccountId(),
                                customer.getAccountStatus(),
                                customer.getVerificationLevel(),
                                payment.paymentReference(),
                                payment.billAmount(),
                                payment.totalAmount(),
                                java.time.Instant.now(clock)),
                            request);
                    if (fraudResult == null) {
                        throw new IllegalStateException("Fraud check service returned no decision");
                    }
                    if (!fraudResult.policyConfigured()) {
                        throw new PaymentException(
                                Reason.FRAUD_POLICY_UNCONFIGURED, fraudResult.reason());
                    }
                    if (!fraudResult.approved()) {
                        String failureReason = (fraudResult.reasonCode() == null
                                ? ""
                                : fraudResult.reasonCode() + ": ") + fraudResult.reason();
                        if (failureReason.length() > FAILURE_REASON_MAX_LENGTH) {
                            failureReason = failureReason.substring(0, FAILURE_REASON_MAX_LENGTH);
                        }
                        if (!paymentStore.rejectInitiated(
                                payment.paymentReference(), failureReason, LocalDateTime.now(clock))) {
                            throw new IllegalStateException(
                                    "Fraud-rejected payment could not be marked Rejected");
                        }
                        return ReservationOutcome.FRAUD_REJECTED;
                    }
                }
                walletService.holdFunds(wallet.getId(), payment.totalAmount(), payment.paymentReference());
                paymentStore.markFundsHeld(payment.paymentReference(), LocalDateTime.now(clock));
                paymentStore.markSentToBiller(payment.paymentReference(), LocalDateTime.now(clock));
                return ReservationOutcome.CLAIMED;
            });
        } catch (WalletOperationException exception) {
            if (exception.getReason() != WalletOperationException.Reason.INSUFFICIENT_FUNDS) {
                throw exception;
            }
            transactions.executeWithoutResult(status ->
                    paymentStore.rejectInitiated(
                            payment.paymentReference(), exception.getMessage(), LocalDateTime.now(clock)));
            return response(requirePayment(payment.paymentReference()), replay);
        }

        if (reservationOutcome == ReservationOutcome.FRAUD_REJECTED) {
            return response(requirePayment(payment.paymentReference()), replay);
        }
        if (reservationOutcome == ReservationOutcome.NOT_CLAIMED) {
            PaymentRecord current = requirePayment(payment.paymentReference());
            if (SENT_TO_BILLER.equals(current.status())) {
                return markUncertain(current, true);
            }
            if (INITIATED.equals(current.status())) {
                throw new IllegalStateException(
                        "Initiated payment could not be claimed for reservation");
            }
            return response(current, true);
        }

        BillerPaymentResult billerResult = invokeBiller(adapter, request, payment.paymentReference());
        paymentResultHandler.handle(new PaymentResult(
                payment.paymentReference(),
                UUID.randomUUID().toString(),
                billerResult.outcome(),
                billerResult.billerTransactionReference(),
                billerResult.errorCode(),
                billerResult.message()));
        return response(requirePayment(payment.paymentReference()), replay);
    }

    private PaymentResponse markUncertain(PaymentRecord payment, boolean replay) {
        paymentResultHandler.handle(new PaymentResult(
                payment.paymentReference(),
                UUID.randomUUID().toString(),
                BillerOutcome.UNKNOWN,
                null,
                "PROCESSING_OUTCOME_UNCERTAIN",
                "Payment may already have been submitted to the biller; reconciliation is required"));
        return response(requirePayment(payment.paymentReference()), replay);
    }

    private BillerAdapter requireAdapter(String billerCode) {
        try {
            return billerAdapterFactory.forBiller(billerCode);
        } catch (IllegalArgumentException exception) {
            throw new PaymentException(Reason.BILLER_ADAPTER_NOT_FOUND, exception.getMessage());
        }
    }

    private BillerPaymentResult invokeBiller(
            BillerAdapter adapter, CreatePaymentRequest request, String paymentReference) {
        try {
            BillerPaymentResult result = adapter.pay(new BillerPaymentRequest(
                    paymentReference,
                    request.billerCode(),
                    request.serviceCode(),
                    request.customerServiceReference(),
                    request.amount(),
                    request.fields()));
            if (result == null || result.outcome() == null) {
                return new BillerPaymentResult(
                        BillerOutcome.UNKNOWN, null, "BAD_BILLER_RESPONSE",
                        "The biller returned no payment outcome");
            }
            return result;
        } catch (RuntimeException exception) {
            LOG.warn("Biller call outcome is uncertain for payment {}", paymentReference, exception);
            return new BillerPaymentResult(
                    BillerOutcome.UNKNOWN, null, "BILLER_CALL_UNCERTAIN",
                    "The biller call did not return a confirmed outcome");
        }
    }

    private Account requireAccount(long accountId, String expectedType) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new PaymentException(Reason.ACCOUNT_NOT_FOUND,
                        "Account does not exist: " + accountId));
        boolean validStatus = "ACTIVE".equalsIgnoreCase(account.getAccountStatus())
                || ("CUSTOMER".equalsIgnoreCase(expectedType)
                        && "BLOCKED".equalsIgnoreCase(account.getAccountStatus()));
        if (!expectedType.equalsIgnoreCase(account.getAccountType()) || !validStatus) {
            throw new PaymentException(Reason.INVALID_ACCOUNT,
                    "Account must be an active " + expectedType.toLowerCase() + " account");
        }
        return account;
    }

    private static void validateCatalogDetails(BillerServiceDetails service, CreatePaymentRequest request) {
        if (service == null || service.minAmount() == null || service.maxAmount() == null) {
            throw new IllegalStateException("Biller catalog returned incomplete service details");
        }
        if (!service.active()) {
            throw new PaymentException(Reason.INACTIVE_BILLER, "Biller service is not active");
        }
        if (request.amount().compareTo(service.minAmount()) < 0
                || request.amount().compareTo(service.maxAmount()) > 0) {
            throw new PaymentException(Reason.INVALID_REQUEST,
                    "Payment amount is outside the biller service limits");
        }
        for (String requiredField : service.requiredFields() == null ? java.util.List.<String>of()
                : service.requiredFields()) {
            String value = request.fields().get(requiredField);
            if (value == null || value.isBlank()) {
                throw new PaymentException(Reason.INVALID_REQUEST,
                        "Required biller field is missing or blank: " + requiredField);
            }
        }
    }

    private static void validateQuote(FeeQuote quote, BigDecimal amount) {
        if (quote == null || quote.serviceId() == null || quote.feeRuleId() == null || quote.result() == null) {
            throw new IllegalStateException("Fee service returned an incomplete payment quote");
        }
        BigDecimal fee = quote.result().serviceFee();
        BigDecimal total = quote.result().finalCustomerAmount();
        BigDecimal commission = quote.result().agentCommission();
        if (fee == null || total == null || commission == null
                || fee.signum() < 0 || fee.compareTo(MAX_AMOUNT) > 0
                || commission.signum() < 0 || commission.compareTo(MAX_AMOUNT) > 0
                || total.compareTo(amount) < 0 || total.compareTo(MAX_AMOUNT) > 0
                || amount.add(fee).compareTo(total) != 0) {
            throw new IllegalStateException("Fee service returned invalid monetary amounts");
        }
        fee.setScale(2, RoundingMode.UNNECESSARY);
        total.setScale(2, RoundingMode.UNNECESSARY);
        commission.setScale(2, RoundingMode.UNNECESSARY);
    }

    private NormalizedRequest normalize(String idempotencyKey, CreatePaymentRequest request) {
        if (request == null) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Payment request is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()
                || idempotencyKey.length() > IDEMPOTENCY_KEY_MAX_LENGTH) {
            throw new PaymentException(Reason.INVALID_REQUEST,
                    "Idempotency-Key must be non-blank and no longer than "
                            + IDEMPOTENCY_KEY_MAX_LENGTH + " characters");
        }
        if (request.customerAccountId() == null || request.customerAccountId() <= 0) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Customer account ID must be positive");
        }
        if (request.agentAccountId() != null && request.agentAccountId() <= 0) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Agent account ID must be positive");
        }
        String billerCode = requiredTrimmed(request.billerCode(), "Biller code", 40);
        String serviceCode = requiredTrimmed(request.serviceCode(), "Service code", 40);
        String customerReference = requiredTrimmed(
                request.customerServiceReference(), "Customer service reference", 120);
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Payment amount must be greater than zero");
        }
        BigDecimal amount;
        try {
            amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new PaymentException(Reason.INVALID_REQUEST,
                    "Payment amount cannot have more than two fractional digits");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Payment amount exceeds the supported range");
        }
        CreatePaymentRequest normalized = new CreatePaymentRequest(
                request.customerAccountId(),
                request.agentAccountId(),
                billerCode,
                serviceCode,
                customerReference,
                amount,
                request.fields());
        if (normalized.fields().keySet().stream().anyMatch(key -> key == null || key.isBlank())) {
            throw new PaymentException(Reason.INVALID_REQUEST, "Biller field names must be non-blank");
        }
        return new NormalizedRequest(
                idempotencyKey,
                normalized,
                fingerprint(normalized));
    }

    private static String requiredTrimmed(String value, String name, int maximumLength) {
        if (value == null || value.isBlank() || value.trim().length() > maximumLength) {
            throw new PaymentException(Reason.INVALID_REQUEST,
                    name + " must be non-blank and no longer than " + maximumLength + " characters");
        }
        return value.trim();
    }

    private PaymentRecord requirePayment(String paymentReference) {
        return paymentStore.findByReference(paymentReference)
                .orElseThrow(() -> new IllegalStateException("Created payment could not be reloaded"));
    }

    private static void requireMatchingFingerprint(PaymentRecord payment, String expectedFingerprint) {
        if (!Objects.equals(payment.requestFingerprint(), expectedFingerprint)) {
            throw new PaymentException(Reason.IDEMPOTENCY_CONFLICT,
                    "Idempotency-Key was already used with a different payment request");
        }
    }

    private static PaymentResponse response(PaymentRecord payment, boolean replay) {
        return new PaymentResponse(
                payment.paymentReference(),
                payment.status(),
                payment.billerCode(),
                payment.serviceCode(),
                payment.billAmount(),
                payment.feeAmount(),
                payment.totalAmount(),
                payment.failureReason(),
                replay);
    }

    private static String fingerprint(CreatePaymentRequest request) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, request.customerAccountId().toString());
        append(canonical, request.agentAccountId() == null ? null : request.agentAccountId().toString());
        append(canonical, request.billerCode());
        append(canonical, request.serviceCode());
        append(canonical, request.customerServiceReference());
        append(canonical, request.amount().toPlainString());
        new TreeMap<>(request.fields()).forEach((name, value) -> {
            append(canonical, name);
            append(canonical, value);
        });
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static void append(StringBuilder target, String value) {
        if (value == null) {
            target.append("-;");
        } else {
            target.append(value.length()).append(':').append(value).append(';');
        }
    }

    private record NormalizedRequest(
            String idempotencyKey,
            CreatePaymentRequest request,
            String fingerprint) {
    }

    private enum ReservationOutcome {
        CLAIMED,
        FRAUD_REJECTED,
        NOT_CLAIMED
    }
}
