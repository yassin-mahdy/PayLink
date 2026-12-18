# Fraud policy implementation

The fraud chain uses the thresholds explicitly stated in `requirements.md`:

- Single payment: 5.00–10,000.00 EGP, inclusive.
- Daily limit: 5,000.00 EGP for `basic`; 30,000.00 EGP for `verified`.
- Velocity: more than five attempts in 60 seconds starts a 10-minute temporary block.

The requirements also mark AMB-10, AMB-23, and AMB-32 unresolved. Accordingly, the default `FraudLimitPolicy` does not choose an amount basis, daily time zone/status set, or velocity-window semantics. It returns an unavailable policy decision; Payment Processing returns HTTP 503 and does not reserve funds or call a biller. The persisted payment remains `Initiated`, so the same idempotency key can be retried after policy configuration.

To enable limit-based decisions, provide a Spring `FraudLimitPolicy` bean. Its inputs define separate amount bases for single and daily limits, the daily calendar/time zone, payment timestamp basis and counted statuses, and the velocity window mode, boundary inclusivity, and attempt scope. `BEFORE_SINGLE_AND_DAILY_LIMITS` counts an otherwise eligible request even if a later amount/daily check rejects it; `AFTER_OTHER_FRAUD_CHECKS` counts only requests that pass those checks. Account-blocked and already-temporarily-blocked requests do not reach the velocity handler. Velocity attempts share the reservation transaction, so an insufficient-wallet rollback also rolls back the attempt record. Confirm these attempt semantics before enabling a policy. The database-backed customer row serializes fraud checks across concurrent requests and application instances.

Blocked account status is checked independently using the account status supplied by Payment Processing. It rejects `BLOCKED` accounts without accessing the Accounts repository from the Fraud module.
