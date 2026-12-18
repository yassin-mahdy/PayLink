CREATE TABLE accounts (
    account_id BIGINT IDENTITY(1,1) NOT NULL,
    account_type VARCHAR(16) NOT NULL,
    verification_level VARCHAR(16) NULL,
    account_status VARCHAR(16) NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_accounts PRIMARY KEY (account_id)
);

CREATE TABLE wallets (
    wallet_id BIGINT IDENTITY(1,1) NOT NULL,
    account_id BIGINT NOT NULL,
    currency_code CHAR(3) NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_wallets PRIMARY KEY (wallet_id),
    CONSTRAINT UQ_wallets_account_id UNIQUE (account_id),
    CONSTRAINT FK_wallets_accounts FOREIGN KEY (account_id)
        REFERENCES accounts (account_id)
);

CREATE TABLE billers (
    biller_id BIGINT IDENTITY(1,1) NOT NULL,
    biller_code VARCHAR(40) NOT NULL,
    biller_name VARCHAR(120) NOT NULL,
    integration_protocol VARCHAR(20) NOT NULL,
    processing_mode VARCHAR(16) NOT NULL,
    base_endpoint_url VARCHAR(500) NULL,
    credential_reference VARCHAR(255) NULL,
    biller_status VARCHAR(16) NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_billers PRIMARY KEY (biller_id),
    CONSTRAINT UQ_billers_biller_code UNIQUE (biller_code)
);

CREATE TABLE biller_services (
    service_id BIGINT IDENTITY(1,1) NOT NULL,
    biller_id BIGINT NOT NULL,
    service_code VARCHAR(40) NOT NULL,
    service_type VARCHAR(20) NOT NULL,
    minimum_amount DECIMAL(19,2) NOT NULL,
    maximum_amount DECIMAL(19,2) NOT NULL,
    is_active BIT NOT NULL,
    CONSTRAINT PK_biller_services PRIMARY KEY (service_id),
    CONSTRAINT UQ_biller_services_biller_service_code UNIQUE (biller_id, service_code),
    CONSTRAINT CK_biller_services_amount_range CHECK (
        minimum_amount >= 0 AND maximum_amount > 0 AND maximum_amount >= minimum_amount
    ),
    CONSTRAINT FK_biller_services_billers FOREIGN KEY (biller_id)
        REFERENCES billers (biller_id)
);

CREATE TABLE biller_service_inputs (
    input_id BIGINT IDENTITY(1,1) NOT NULL,
    service_id BIGINT NOT NULL,
    input_name VARCHAR(60) NOT NULL,
    display_label VARCHAR(100) NOT NULL,
    input_type VARCHAR(20) NOT NULL,
    is_required BIT NOT NULL,
    display_order INTEGER NOT NULL,
    CONSTRAINT PK_biller_service_inputs PRIMARY KEY (input_id),
    CONSTRAINT UQ_biller_service_inputs_service_input_name UNIQUE (service_id, input_name),
    CONSTRAINT FK_biller_service_inputs_biller_services FOREIGN KEY (service_id)
        REFERENCES biller_services (service_id)
);

CREATE TABLE fee_rules (
    fee_rule_id BIGINT IDENTITY(1,1) NOT NULL,
    service_id BIGINT NULL,
    biller_id BIGINT NULL,
    rule_scope VARCHAR(20) NOT NULL,
    calculation_method VARCHAR(16) NOT NULL,
    fixed_fee DECIMAL(19,2) NULL,
    percentage_rate DECIMAL(9,4) NULL,
    minimum_fee DECIMAL(19,2) NULL,
    tier_threshold DECIMAL(19,2) NULL,
    fee_at_or_below DECIMAL(19,2) NULL,
    fee_above DECIMAL(19,2) NULL,
    valid_from DATETIME2 NULL,
    valid_to DATETIME2 NULL,
    is_enabled BIT NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_fee_rules PRIMARY KEY (fee_rule_id),
    CONSTRAINT CK_fee_rules_scope CHECK (
        (rule_scope = 'SERVICE' AND service_id IS NOT NULL AND biller_id IS NULL)
        OR
        (rule_scope = 'BILLER_PROMOTION' AND service_id IS NULL AND biller_id IS NOT NULL)
    ),
    CONSTRAINT CK_fee_rules_nonnegative_values CHECK (
        (fixed_fee IS NULL OR fixed_fee >= 0)
        AND (percentage_rate IS NULL OR percentage_rate >= 0)
        AND (minimum_fee IS NULL OR minimum_fee >= 0)
        AND (tier_threshold IS NULL OR tier_threshold >= 0)
        AND (fee_at_or_below IS NULL OR fee_at_or_below >= 0)
        AND (fee_above IS NULL OR fee_above >= 0)
    ),
    CONSTRAINT CK_fee_rules_validity_period CHECK (
        valid_from IS NULL OR valid_to IS NULL OR valid_to > valid_from
    ),
    CONSTRAINT FK_fee_rules_biller_services FOREIGN KEY (service_id)
        REFERENCES biller_services (service_id),
    CONSTRAINT FK_fee_rules_billers FOREIGN KEY (biller_id)
        REFERENCES billers (biller_id)
);

CREATE TABLE payments (
    payment_id BIGINT IDENTITY(1,1) NOT NULL,
    customer_account_id BIGINT NOT NULL,
    agent_account_id BIGINT NULL,
    service_id BIGINT NOT NULL,
    fee_rule_id BIGINT NOT NULL,
    payment_reference VARCHAR(80) NOT NULL,
    customer_service_reference VARCHAR(120) NOT NULL,
    bill_amount DECIMAL(19,2) NOT NULL,
    fee_amount DECIMAL(19,2) NOT NULL,
    total_amount DECIMAL(19,2) NOT NULL,
    commission_amount DECIMAL(19,2) NOT NULL,
    current_status VARCHAR(16) NOT NULL,
    created_at DATETIME2 NOT NULL,
    updated_at DATETIME2 NOT NULL,
    completed_at DATETIME2 NULL,
    failure_reason VARCHAR(500) NULL,
    CONSTRAINT PK_payments PRIMARY KEY (payment_id),
    CONSTRAINT UQ_payments_payment_reference UNIQUE (payment_reference),
    CONSTRAINT CK_payments_amounts CHECK (
        bill_amount > 0
        AND fee_amount >= 0
        AND total_amount > 0
        AND commission_amount >= 0
    ),
    CONSTRAINT CK_payments_current_status CHECK (
        current_status IN (
            'Initiated', 'FundsHeld', 'SentToBiller', 'Completed',
            'Rejected', 'Failed', 'Unknown', 'Refunded'
        )
    ),
    CONSTRAINT FK_payments_customer_accounts FOREIGN KEY (customer_account_id)
        REFERENCES accounts (account_id),
    CONSTRAINT FK_payments_agent_accounts FOREIGN KEY (agent_account_id)
        REFERENCES accounts (account_id),
    CONSTRAINT FK_payments_biller_services FOREIGN KEY (service_id)
        REFERENCES biller_services (service_id),
    CONSTRAINT FK_payments_fee_rules FOREIGN KEY (fee_rule_id)
        REFERENCES fee_rules (fee_rule_id)
);

CREATE TABLE payment_idempotency_keys (
    idempotency_id BIGINT IDENTITY(1,1) NOT NULL,
    customer_account_id BIGINT NOT NULL,
    payment_id BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint VARCHAR(128) NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_payment_idempotency_keys PRIMARY KEY (idempotency_id),
    CONSTRAINT UQ_payment_idempotency_keys_payment_id UNIQUE (payment_id),
    CONSTRAINT UQ_payment_idempotency_keys_customer_key UNIQUE (customer_account_id, idempotency_key),
    CONSTRAINT FK_payment_idempotency_keys_customer_accounts FOREIGN KEY (customer_account_id)
        REFERENCES accounts (account_id),
    CONSTRAINT FK_payment_idempotency_keys_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id)
);

CREATE TABLE payment_attempts (
    attempt_id BIGINT IDENTITY(1,1) NOT NULL,
    payment_id BIGINT NOT NULL,
    biller_id BIGINT NOT NULL,
    attempt_number INTEGER NOT NULL,
    attempt_kind VARCHAR(16) NOT NULL,
    request_reference VARCHAR(120) NULL,
    biller_transaction_reference VARCHAR(120) NULL,
    callback_identifier VARCHAR(120) NULL,
    attempt_outcome VARCHAR(20) NOT NULL,
    response_code VARCHAR(60) NULL,
    response_message VARCHAR(500) NULL,
    requested_at DATETIME2 NOT NULL,
    responded_at DATETIME2 NULL,
    CONSTRAINT PK_payment_attempts PRIMARY KEY (attempt_id),
    CONSTRAINT UQ_payment_attempts_payment_attempt_number UNIQUE (payment_id, attempt_number),
    CONSTRAINT CK_payment_attempts_attempt_number CHECK (attempt_number >= 1),
    CONSTRAINT FK_payment_attempts_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id),
    CONSTRAINT FK_payment_attempts_billers FOREIGN KEY (biller_id)
        REFERENCES billers (biller_id)
);

CREATE UNIQUE INDEX UX_payment_attempts_biller_callback_identifier
    ON payment_attempts (biller_id, callback_identifier)
    WHERE callback_identifier IS NOT NULL;

CREATE TABLE payment_status_history (
    history_id BIGINT IDENTITY(1,1) NOT NULL,
    payment_id BIGINT NOT NULL,
    sequence_number INTEGER NOT NULL,
    from_status VARCHAR(16) NULL,
    to_status VARCHAR(16) NOT NULL,
    event_source VARCHAR(24) NOT NULL,
    reason VARCHAR(500) NULL,
    changed_at DATETIME2 NOT NULL,
    CONSTRAINT PK_payment_status_history PRIMARY KEY (history_id),
    CONSTRAINT UQ_payment_status_history_payment_sequence UNIQUE (payment_id, sequence_number),
    CONSTRAINT CK_payment_status_history_statuses CHECK (
        to_status IN (
            'Initiated', 'FundsHeld', 'SentToBiller', 'Completed',
            'Rejected', 'Failed', 'Unknown', 'Refunded'
        )
        AND (
            from_status IS NULL
            OR from_status IN (
                'Initiated', 'FundsHeld', 'SentToBiller', 'Completed',
                'Rejected', 'Failed', 'Unknown', 'Refunded'
            )
        )
    ),
    CONSTRAINT FK_payment_status_history_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id)
);

CREATE TABLE audit_logs (
    audit_id BIGINT IDENTITY(1,1) NOT NULL,
    actor_account_id BIGINT NULL,
    payment_id BIGINT NULL,
    action_type VARCHAR(40) NOT NULL,
    target_type VARCHAR(40) NOT NULL,
    target_reference VARCHAR(120) NULL,
    reason VARCHAR(500) NOT NULL,
    occurred_at DATETIME2 NOT NULL,
    CONSTRAINT PK_audit_logs PRIMARY KEY (audit_id),
    CONSTRAINT FK_audit_logs_actor_accounts FOREIGN KEY (actor_account_id)
        REFERENCES accounts (account_id),
    CONSTRAINT FK_audit_logs_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id)
);

CREATE TABLE wallet_holds (
    hold_id BIGINT IDENTITY(1,1) NOT NULL,
    wallet_id BIGINT NOT NULL,
    payment_id BIGINT NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    hold_status VARCHAR(16) NOT NULL,
    created_at DATETIME2 NOT NULL,
    resolved_at DATETIME2 NULL,
    CONSTRAINT PK_wallet_holds PRIMARY KEY (hold_id),
    CONSTRAINT UQ_wallet_holds_payment_id UNIQUE (payment_id),
    CONSTRAINT CK_wallet_holds_amount CHECK (amount > 0),
    CONSTRAINT CK_wallet_holds_status CHECK (hold_status IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
    CONSTRAINT FK_wallet_holds_wallets FOREIGN KEY (wallet_id)
        REFERENCES wallets (wallet_id),
    CONSTRAINT FK_wallet_holds_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id)
);

CREATE TABLE wallet_ledger_entries (
    ledger_entry_id BIGINT IDENTITY(1,1) NOT NULL,
    wallet_id BIGINT NOT NULL,
    payment_id BIGINT NULL,
    audit_id BIGINT NOT NULL,
    entry_group_id UNIQUEIDENTIFIER NOT NULL,
    entry_type VARCHAR(24) NOT NULL,
    balance_bucket VARCHAR(12) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_wallet_ledger_entries PRIMARY KEY (ledger_entry_id),
    CONSTRAINT UQ_wallet_ledger_entries_audit_id UNIQUE (audit_id),
    CONSTRAINT FK_wallet_ledger_entries_wallets FOREIGN KEY (wallet_id)
        REFERENCES wallets (wallet_id),
    CONSTRAINT FK_wallet_ledger_entries_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id),
    CONSTRAINT FK_wallet_ledger_entries_audit_logs FOREIGN KEY (audit_id)
        REFERENCES audit_logs (audit_id)
);

CREATE TABLE notifications (
    notification_id BIGINT IDENTITY(1,1) NOT NULL,
    payment_id BIGINT NOT NULL,
    recipient_account_id BIGINT NOT NULL,
    channel VARCHAR(12) NOT NULL,
    notification_type VARCHAR(30) NOT NULL,
    delivery_status VARCHAR(16) NOT NULL,
    attempt_count INTEGER NOT NULL,
    next_retry_at DATETIME2 NULL,
    delivered_at DATETIME2 NULL,
    last_error VARCHAR(500) NULL,
    created_at DATETIME2 NOT NULL,
    CONSTRAINT PK_notifications PRIMARY KEY (notification_id),
    CONSTRAINT CK_notifications_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT FK_notifications_payments FOREIGN KEY (payment_id)
        REFERENCES payments (payment_id),
    CONSTRAINT FK_notifications_recipient_accounts FOREIGN KEY (recipient_account_id)
        REFERENCES accounts (account_id)
);

CREATE TABLE outbox_events (
    outbox_id BIGINT IDENTITY(1,1) NOT NULL,
    event_id UNIQUEIDENTIFIER NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    aggregate_reference VARCHAR(80) NOT NULL,
    payload NVARCHAR(MAX) NOT NULL,
    occurred_at DATETIME2 NOT NULL,
    published_at DATETIME2 NULL,
    publish_status VARCHAR(16) NOT NULL,
    CONSTRAINT PK_outbox_events PRIMARY KEY (outbox_id),
    CONSTRAINT UQ_outbox_events_event_id UNIQUE (event_id)
);

CREATE TABLE settlement_batches (
    batch_id BIGINT IDENTITY(1,1) NOT NULL,
    biller_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    processing_status VARCHAR(20) NOT NULL,
    received_at DATETIME2 NOT NULL,
    processed_at DATETIME2 NULL,
    CONSTRAINT PK_settlement_batches PRIMARY KEY (batch_id),
    CONSTRAINT FK_settlement_batches_billers FOREIGN KEY (biller_id)
        REFERENCES billers (biller_id)
);

CREATE TABLE settlement_records (
    settlement_record_id BIGINT IDENTITY(1,1) NOT NULL,
    batch_id BIGINT NOT NULL,
    matched_payment_id BIGINT NULL,
    external_payment_reference VARCHAR(120) NOT NULL,
    external_transaction_reference VARCHAR(120) NULL,
    settlement_amount DECIMAL(19,2) NOT NULL,
    biller_status VARCHAR(30) NOT NULL,
    settled_at DATETIME2 NULL,
    match_status VARCHAR(20) NOT NULL,
    discrepancy_reason VARCHAR(500) NULL,
    CONSTRAINT PK_settlement_records PRIMARY KEY (settlement_record_id),
    CONSTRAINT CK_settlement_records_amount CHECK (settlement_amount > 0),
    CONSTRAINT FK_settlement_records_settlement_batches FOREIGN KEY (batch_id)
        REFERENCES settlement_batches (batch_id),
    CONSTRAINT FK_settlement_records_payments FOREIGN KEY (matched_payment_id)
        REFERENCES payments (payment_id)
);
