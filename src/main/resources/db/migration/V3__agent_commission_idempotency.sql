CREATE UNIQUE INDEX UX_wallet_ledger_entries_agent_commission_payment
    ON wallet_ledger_entries (payment_id)
    WHERE entry_type = 'AGENT_COMMISSION'
      AND payment_id IS NOT NULL;
