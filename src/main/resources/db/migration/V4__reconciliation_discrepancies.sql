CREATE TABLE reconciliation_discrepancies (
    discrepancy_id BIGINT IDENTITY(1,1) NOT NULL,
    payment_reference VARCHAR(120) NOT NULL,
    reason VARCHAR(60) NOT NULL,
    message VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL,
    detected_at DATETIME2 NOT NULL,
    CONSTRAINT PK_reconciliation_discrepancies PRIMARY KEY (discrepancy_id),
    CONSTRAINT UQ_reconciliation_discrepancies_payment_reason UNIQUE (payment_reference, reason),
    CONSTRAINT CK_reconciliation_discrepancies_status CHECK (status IN ('OPEN', 'REVIEWED'))
);
