package com.paylink.paylink.wallet;

import java.math.BigDecimal;

public interface WalletService {

    void holdFunds(Long walletId, BigDecimal amount, String paymentReference);

    void captureHeldFunds(String paymentReference);

    void releaseHeldFunds(String paymentReference);

    void refundCapturedFunds(String paymentReference);

    void fundWallet(Long walletId, BigDecimal amount, String externalReference);

    /**
     * Credits an agent's available wallet balance for a completed payment.
     * Payment Processing must call this only after the payment reaches Completed.
     */
    void creditAgentCommission(Long agentAccountId, BigDecimal amount, String paymentReference);

    BigDecimal getAvailableBalance(Long walletId);
}
