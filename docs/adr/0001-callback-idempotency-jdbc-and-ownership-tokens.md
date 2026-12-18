# ADR 0001: Plain JDBC and Ownership Tokens for Callback Idempotency

- **Status:** Accepted
- **Scope:** Biller Integration / Callbacks (Hard Case 6)
- **Migration:** `V4__processed_callback_events.sql`

## Context

Asynchronous biller callbacks (such as TopUpNet) can be delivered more than once or arrive concurrently after a restart. In-memory deduplication is lost on restart, and JPA `save()` on an entity with an assigned ID can turn into an update, allowing two concurrent copies to pass.

In addition, if Worker A's reservation expires and Worker B takes it over, Worker A could wake up and call `markProcessed()` or `release()` on Worker B's reservation.

## Decision

1. Store callback events in `processed_callback_events` with primary key `(biller_code, event_id)` using plain JDBC (`JdbcCallbackEventStore`).
2. Reserve each event with an `INSERT` before invoking Payments. Only one concurrent `INSERT` succeeds; duplicates receive `DuplicateKeyException`.
3. Issue a unique UUID `reservation_token` on every successful reservation (including stale takeover).
4. Require the matching `reservation_token` and `event_status = 'PROCESSING'` in both `markProcessed()` and `release()`, enforced in both JDBC and in-memory implementations.

## Consequences

- Duplicate callbacks are ignored across restarts and concurrent deliveries.
- A stale worker cannot corrupt a reservation taken over by another worker.
- Production SQL Server executes `DATETIME2` columns from `V4`; unit tests on H2 translate `DATETIME2` to `TIMESTAMP` when loading the migration SQL.
