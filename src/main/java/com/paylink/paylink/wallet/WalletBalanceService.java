package com.paylink.paylink.wallet;

import org.springframework.stereotype.Service;

@Service
public class WalletBalanceService {

    private final WalletLedgerEntryRepository ledgerEntryRepository;

    public WalletBalanceService(WalletLedgerEntryRepository ledgerEntryRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    public WalletBalance calculateBalance(Long walletId) {
        return ledgerEntryRepository.calculateBalanceByWalletId(walletId);
    }
}
