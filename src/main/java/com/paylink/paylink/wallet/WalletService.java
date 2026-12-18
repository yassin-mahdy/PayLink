package com.paylink.paylink.wallet;

import java.math.BigDecimal;

public interface WalletService {

    void holdFunds(Long walletId, BigDecimal amount, String paymentReference);

    void captureHeldFunds(String paymentReference);

    void releaseHeldFunds(String paymentReference);

    void refundCapturedFunds(String paymentReference);

    void fundWallet(Long walletId, BigDecimal amount, String externalReference);

    BigDecimal getAvailableBalance(Long walletId);
}
