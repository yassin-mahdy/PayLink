CREATE TABLE processed_callback_events (
    event_id VARCHAR(120) NOT NULL,
    payment_reference VARCHAR(120) NOT NULL,
    processed_at DATETIME2 NOT NULL,
    CONSTRAINT PK_processed_callback_events PRIMARY KEY (event_id)
);
