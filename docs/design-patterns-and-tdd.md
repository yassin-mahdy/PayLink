# Design Patterns & TDD Evidence (Biller Integration, Catalog, Callback, Reconciliation)

## 1. Adapter Pattern (`BillerGateway` / `BillerAdapter`)

- **Problem:** Each biller exposes a different protocol and payload shape (ElectroCo REST/JSON v1/v2, AquaCo XML/SOAP-style, TopUpNet async REST/JSON with callbacks).
- **Solution:** `BillerGateway` defines the single contract Payments uses (`inquire`, `pay`, `checkPaymentStatus`). `BillerAdapter` extends `BillerGateway` and adds `billerCode()`. Each concrete adapter translates its biller's protocol, error codes, and timeouts into the shared DTOs.
- **Timeout rule (Hard Case 2):** When a live biller does not respond within 10 seconds, the adapter returns `UNKNOWN` with `TIMEOUT` instead of `FAILED` and never retries the payment call itself. This prevents releasing held funds prematurely and avoids double charging.

## 2. Factory Pattern (`BillerAdapterFactory`)

- **Problem:** Selecting an adapter with `if/else` or `switch` forces modifying core code every time a new biller is added (Hard Case 8).
- **Solution:** `BillerAdapterFactory` accepts a `List<BillerAdapter>` and indexes them into a map keyed by `billerCode()`.
  - `forBiller(code)` returns the matching adapter or throws `IllegalArgumentException` for unknown/null codes.
  - Duplicate codes fail fast in the constructor with `IllegalStateException`.
- **Why not `@Component` initially?** While no adapter beans existed yet, annotating the factory with `@Component` would fail Spring startup due to the empty constructor list.

## 3. Callback Idempotency & Ownership Token (Hard Case 6)

- Callbacks are verified with HMAC-SHA256 using length-prefixed canonical encoding across all request fields (`length:value;`) to prevent field-boundary tampering.
- `JdbcCallbackEventStore` stores events in `processed_callback_events` (migration `V4`) using plain JDBC `INSERT` on primary key `(biller_code, event_id)` instead of JPA `save()`.
- **Ownership Token:** `tryReserve()` generates a unique UUID token. `markProcessed()` and `release()` only modify rows where `event_status = 'PROCESSING'` and `reservation_token` matches. If a stale reservation times out and Worker B takes it over, Worker B gets a new token and Worker A can no longer mutate Worker B's reservation.

## 4. TDD Evidence (Test Commit Before Implementation Commit)

| Feature                           | Test Commit (Red)    | Implementation Commit (Green) |
| --------------------------------- | -------------------- | ----------------------------- |
| Biller Catalog REST endpoints     | `643582a`            | `c276c1d`                     |
| Catalog HTTP validation           | `5487816`            | `bd582f5`                     |
| Catalog thread safety             | `e5724da`            | `eef67a7`                     |
| Catalog SQL persistence           | `760cd0a`            | `d60a1ae`                     |
| `BillerCatalogService`            | `cd56191`            | `96084ab`                     |
| Callback receiver                 | `93c7cec`            | `6774aff`                     |
| Callback endpoint                 | `ff0fce2`            | `6b5e47e`                     |
| Callback hardening & tampering    | `6c6a23d`            | `e7409b0`, `6b8e352`          |
| Reconciliation rules              | `80c350f`            | `330168b`                     |
| Settlement CSV parser             | `22c638f`            | `fda2a40`                     |
| Settlement importer               | `0b20771`            | `aa042d2`                     |
| Settlement upload endpoint        | `d9c3b31`            | `093da06`                     |
| Discrepancy DB persistence (`V3`) | `7943869`            | `9cfb3bd`                     |
| SMS/Email/Push backoff            | `2977025`, `d4f994e` | `c5bc588`, `57675b2`          |
| Notification sender bean          | `c292407`            | `c3d865f`                     |
| RabbitMQ consumer                 | `a3f0cb6`            | `8374a5c`                     |

# Developer A — Design Patterns

## 1. Strategy Pattern — Fee Calculation

### Problem

PayLink supports different fee-calculation rules, including fixed, percentage-based, and tiered fees. Implementing all these rules inside one large conditional statement would make the fee service harder to extend, test, and maintain.

### Original implementation

[Insert the original fee-calculation implementation from Git history, before the Strategy refactoring. Include the relevant code or a short excerpt.]

### AI refactoring prompt

[Insert the actual prompt used to request the Strategy refactoring.]

### AI-generated answer

[Summarize the proposed strategy interface, concrete strategies, and selection mechanism. Include the original AI response or a representative excerpt.]

### Critique

The Strategy approach separates each calculation rule into its own implementation. This makes individual rules easier to test and allows new fee strategies to be introduced without putting all calculation logic into the main service.

However, the pattern should not introduce unnecessary abstractions. The selection mechanism must also handle duplicate or missing strategy definitions safely.

### Final implementation

PayLink uses separate implementations for:

- `FixedFeeStrategy`
- `PercentageFeeStrategy`
- `TieredFeeStrategy`

`FeeServiceImpl` selects the applicable strategy and delegates the calculation to it.

### Repository mapping

`src/main/java/com/paylink/paylink/fees/`

`src/main/java/com/paylink/paylink/fees/strategy/`

`src/test/java/com/paylink/paylink/fees/`

---

## 2. State Pattern — Payment Lifecycle

### Problem

A payment moves through several lifecycle states, such as `Initiated`, `FundsHeld`, `SentToBiller`, `Completed`, `Failed`, and `Unknown`.

Not every transition is valid. For example, a completed payment must not be processed again as though it were still awaiting a biller response. Invalid or competing transitions could cause incorrect financial operations.

### Original implementation

[Insert the original payment-state handling from Git history. Show how lifecycle decisions were handled before the current implementation.]

### AI refactoring prompt

[Insert the actual prompt used to request the payment-state refactoring.]

### AI-generated answer

[Summarize the proposed state representation and transition handling. Include the actual AI response or a representative excerpt.]

### Critique

The lifecycle implementation must enforce valid transitions and ensure that payment status changes remain consistent with wallet operations.

A particularly important requirement is that the payment status update, status-history entry, and corresponding financial operation must be handled consistently. An uncertain biller response must preserve the wallet hold rather than automatically releasing it.

The implementation must also avoid resubmitting a payment to a biller merely because its result is unknown.

### Final implementation

The payment lifecycle is coordinated through the payment-processing module. The implementation uses conditional state transitions and records lifecycle history, including the transition cause.

The result handler coordinates successful and failed outcomes with wallet operations. Unknown payments retain their holds and can be resolved through status re-querying.

**Implementation evidence to attach:** the actual payment-state representation, transition logic, result handler, status-history persistence, and relevant lifecycle tests.

### Repository mapping

`src/main/java/com/paylink/paylink/payments/`

`src/main/java/com/paylink/paylink/payments/persistence/`

`src/main/resources/db/migration/`

`src/test/java/com/paylink/paylink/payments/`

[Confirm the exact classes that implement the State pattern before describing this as a classic GoF State implementation.]

---

## 3. Chain of Responsibility — Fraud Checks

### Problem

Before a payment is executed, PayLink must evaluate several independent fraud rules, including single-payment limits, daily limits, and payment velocity.

Combining every rule into one large method would make the fraud logic difficult to extend and test independently.

### Original implementation

[Insert the original payment-validation implementation from Git history, before the fraud chain was introduced. If no previous fraud implementation existed, explicitly state that the fraud checks were introduced as a new feature rather than claiming a refactoring.]

### AI refactoring prompt

[Insert the actual prompt used to request the Chain of Responsibility implementation.]

### AI-generated answer

[Summarize the proposed chain, its handlers, and how a rejection stops further processing. Include the actual AI response or a representative excerpt.]

### Critique

The Chain of Responsibility separates fraud rules into independent checks. Each check can evaluate the payment and either allow processing to continue or reject it.

This improves extensibility because new rules can be introduced without expanding one central conditional block.

However, the order of checks must be deterministic, and the chain must fail safely if a required fraud policy cannot be evaluated. Policy ambiguity should not silently result in approval.

### Final implementation

The fraud module contains independent rule handlers coordinated through a chain. The chain is integrated into payment processing before wallet funds are held.

The implementation covers single-payment limits, daily limits, and velocity checks. Fraud decisions are tested independently and through payment-processing tests.

### Repository mapping

`src/main/java/com/paylink/paylink/fraud/`

`src/main/java/com/paylink/paylink/payments/`

`src/main/resources/db/migration/`

`src/test/java/com/paylink/paylink/fraud/`

`src/test/java/com/paylink/paylink/payments/`

---

## 4. Developer A Pattern Mapping

| Pattern                 | Module             | Repository folder                          |
| ----------------------- | ------------------ | ------------------------------------------ |
| Strategy                | Fees               | `fees/` and `fees/strategy/`               |
| State                   | Payments           | `payments/` and `payments/persistence/`    |
| Chain of Responsibility | Fraud              | `fraud/`                                   |
| Adapter                 | Biller Integration | See the existing integration documentation |
| Factory                 | Biller Integration | See the existing integration documentation |
