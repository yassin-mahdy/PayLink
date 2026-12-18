CREATE TABLE fraud_velocity_state (
    customer_account_id BIGINT NOT NULL,
    blocked_until DATETIME2 NULL,
    CONSTRAINT PK_fraud_velocity_state PRIMARY KEY (customer_account_id),
    CONSTRAINT FK_fraud_velocity_state_accounts FOREIGN KEY (customer_account_id)
        REFERENCES accounts (account_id)
);

INSERT INTO fraud_velocity_state (customer_account_id, blocked_until)
SELECT account_id, NULL
FROM accounts;

CREATE TABLE fraud_velocity_attempts (
    customer_account_id BIGINT NOT NULL,
    payment_reference VARCHAR(80) NOT NULL,
    attempted_at DATETIME2 NOT NULL,
    CONSTRAINT PK_fraud_velocity_attempts PRIMARY KEY (payment_reference),
    CONSTRAINT FK_fraud_velocity_attempts_accounts FOREIGN KEY (customer_account_id)
        REFERENCES accounts (account_id),
    CONSTRAINT FK_fraud_velocity_attempts_payments FOREIGN KEY (payment_reference)
        REFERENCES payments (payment_reference)
);

CREATE INDEX IX_fraud_velocity_attempts_account_time
    ON fraud_velocity_attempts (customer_account_id, attempted_at);
