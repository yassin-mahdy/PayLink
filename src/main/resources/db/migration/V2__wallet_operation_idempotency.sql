CREATE UNIQUE INDEX UX_audit_logs_wallet_top_up_reference
    ON audit_logs (target_reference)
    WHERE action_type = 'WALLET_TOP_UP'
      AND target_reference IS NOT NULL;

CREATE UNIQUE INDEX UX_wallet_ledger_entries_refund_payment
    ON wallet_ledger_entries (payment_id)
    WHERE entry_type = 'REFUND'
      AND payment_id IS NOT NULL;
