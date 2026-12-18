CREATE TABLE processed_callback_events (
    biller_code VARCHAR(40) NOT NULL,
    event_id VARCHAR(120) NOT NULL,
    payment_reference VARCHAR(120) NOT NULL,
    event_status VARCHAR(16) NOT NULL,
    reserved_at DATETIME2 NOT NULL,
    reservation_token VARCHAR(64) NOT NULL,
    processed_at DATETIME2 NULL,
    CONSTRAINT PK_processed_callback_events PRIMARY KEY (biller_code, event_id),
    CONSTRAINT CK_processed_callback_events_status CHECK (event_status IN ('PROCESSING', 'PROCESSED'))
);
