package com.paylink.paylink.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.paylink.accounts.Account;
import com.paylink.paylink.accounts.AccountRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class WalletBalanceServiceTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private WalletLedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private WalletBalanceService walletBalanceService;

    @Test
    void aWalletWithoutLedgerEntriesHasZeroBalances() {
        Wallet wallet = createWallet();

        WalletBalance balance = walletBalanceService.calculateBalance(wallet.getId());

        assertThat(balance.availableBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.heldBalance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void sumsMultiplePositiveAndNegativeAvailableEntries() {
        Wallet wallet = createWallet();
        addEntry(wallet, "AVAILABLE", "100.25");
        addEntry(wallet, "AVAILABLE", "-20.10");
        addEntry(wallet, "AVAILABLE", "5.00");

        WalletBalance balance = walletBalanceService.calculateBalance(wallet.getId());

        assertThat(balance.availableBalance()).isEqualByComparingTo("85.15");
        assertThat(balance.heldBalance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void calculatesHeldBalanceWhenThereAreNoAvailableEntries() {
        Wallet wallet = createWallet();
        addEntry(wallet, "HELD", "50.00");
        addEntry(wallet, "HELD", "-12.50");

        WalletBalance balance = walletBalanceService.calculateBalance(wallet.getId());

        assertThat(balance.availableBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.heldBalance()).isEqualByComparingTo("37.50");
    }

    @Test
    void calculatesBothBucketsSeparatelyAndIncludesSignedAmounts() {
        Wallet wallet = createWallet();
        addEntry(wallet, "AVAILABLE", "250.00");
        addEntry(wallet, "AVAILABLE", "-40.25");
        addEntry(wallet, "HELD", "75.00");
        addEntry(wallet, "HELD", "-15.50");

        WalletBalance balance = walletBalanceService.calculateBalance(wallet.getId());

        assertThat(balance.availableBalance()).isEqualByComparingTo("209.75");
        assertThat(balance.heldBalance()).isEqualByComparingTo("59.50");
    }

    @Test
    void entriesForAnotherWalletDoNotAffectTheCalculatedBalance() {
        Wallet wallet = createWallet();
        Wallet anotherWallet = createWallet();
        addEntry(wallet, "AVAILABLE", "30.00");
        addEntry(anotherWallet, "AVAILABLE", "900.00");
        addEntry(anotherWallet, "HELD", "-100.00");

        WalletBalance balance = walletBalanceService.calculateBalance(wallet.getId());

        assertThat(balance.availableBalance()).isEqualByComparingTo("30.00");
        assertThat(balance.heldBalance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private Wallet createWallet() {
        Account account = accountRepository.save(
                new Account("CUSTOMER", "BASIC", "ACTIVE", LocalDateTime.now()));
        return walletRepository.save(new Wallet(account, "EGP", LocalDateTime.now()));
    }

    private void addEntry(Wallet wallet, String bucket, String amount) {
        ledgerEntryRepository.save(new WalletLedgerEntry(
                wallet,
                null,
                Math.abs(UUID.randomUUID().getLeastSignificantBits()),
                UUID.randomUUID(),
                "ADJUSTMENT",
                bucket,
                new BigDecimal(amount),
                LocalDateTime.now()));
    }
}
