package com.paylink.paylink.wallet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletLedgerEntryRepository extends JpaRepository<WalletLedgerEntry, Long> {

    List<WalletLedgerEntry> findByWallet_Id(Long walletId);

    @Query("""
            SELECT new com.paylink.paylink.wallet.WalletBalance(
                COALESCE(SUM(CASE WHEN entry.balanceBucket = 'AVAILABLE' THEN entry.amount ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN entry.balanceBucket = 'HELD' THEN entry.amount ELSE 0 END), 0)
            )
            FROM WalletLedgerEntry entry
            WHERE entry.wallet.id = :walletId
            """)
    WalletBalance calculateBalanceByWalletId(@Param("walletId") Long walletId);

    List<WalletLedgerEntry> findByPaymentId(Long paymentId);

    Optional<WalletLedgerEntry> findByPaymentIdAndEntryType(Long paymentId, String entryType);

    Optional<WalletLedgerEntry> findByAuditId(Long auditId);

    List<WalletLedgerEntry> findByEntryGroupId(UUID entryGroupId);
}
