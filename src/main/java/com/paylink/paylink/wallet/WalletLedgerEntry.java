package com.paylink.paylink.wallet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "wallet_ledger_entries")
public class WalletLedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ledger_entry_id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "audit_id", nullable = false, unique = true)
    private Long auditId;

    @Column(name = "entry_group_id", nullable = false)
    private UUID entryGroupId;

    @Column(name = "entry_type", nullable = false, length = 24)
    private String entryType;

    @Column(name = "balance_bucket", nullable = false, length = 12)
    private String balanceBucket;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected WalletLedgerEntry() {
    }

    public WalletLedgerEntry(Wallet wallet, Long paymentId, Long auditId, UUID entryGroupId,
            String entryType, String balanceBucket, BigDecimal amount, LocalDateTime createdAt) {
        this.wallet = wallet;
        this.paymentId = paymentId;
        this.auditId = auditId;
        this.entryGroupId = entryGroupId;
        this.entryType = entryType;
        this.balanceBucket = balanceBucket;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public void setWallet(Wallet wallet) {
        this.wallet = wallet;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(Long paymentId) {
        this.paymentId = paymentId;
    }

    public Long getAuditId() {
        return auditId;
    }

    public void setAuditId(Long auditId) {
        this.auditId = auditId;
    }

    public UUID getEntryGroupId() {
        return entryGroupId;
    }

    public void setEntryGroupId(UUID entryGroupId) {
        this.entryGroupId = entryGroupId;
    }

    public String getEntryType() {
        return entryType;
    }

    public void setEntryType(String entryType) {
        this.entryType = entryType;
    }

    public String getBalanceBucket() {
        return balanceBucket;
    }

    public void setBalanceBucket(String balanceBucket) {
        this.balanceBucket = balanceBucket;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
