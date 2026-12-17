package com.paylink.paylink.wallet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletLedgerEntryRepository extends JpaRepository<WalletLedgerEntry, Long> {

    List<WalletLedgerEntry> findByWallet_Id(Long walletId);

    List<WalletLedgerEntry> findByPaymentId(Long paymentId);

    Optional<WalletLedgerEntry> findByAuditId(Long auditId);

    List<WalletLedgerEntry> findByEntryGroupId(UUID entryGroupId);
}
