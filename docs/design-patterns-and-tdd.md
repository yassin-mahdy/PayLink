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

| Feature | Test Commit (Red) | Implementation Commit (Green) |
| --- | --- | --- |
| Biller Catalog REST endpoints | `643582a` | `c276c1d` |
| Catalog HTTP validation | `5487816` | `bd582f5` |
| Catalog thread safety | `e5724da` | `eef67a7` |
| Catalog SQL persistence | `760cd0a` | `d60a1ae` |
| `BillerCatalogService` | `cd56191` | `96084ab` |
| Callback receiver | `93c7cec` | `6774aff` |
| Callback endpoint | `ff0fce2` | `6b5e47e` |
| Callback hardening & tampering | `6c6a23d` | `e7409b0`, `6b8e352` |
| Reconciliation rules | `80c350f` | `330168b` |
| Settlement CSV parser | `22c638f` | `fda2a40` |
| Settlement importer | `0b20771` | `aa042d2` |
| Settlement upload endpoint | `d9c3b31` | `093da06` |
| Discrepancy DB persistence (`V3`) | `7943869` | `9cfb3bd` |
| SMS/Email/Push backoff | `2977025`, `d4f994e` | `c5bc588`, `57675b2` |
| Notification sender bean | `c292407` | `c3d865f` |
| RabbitMQ consumer | `a3f0cb6` | `8374a5c` |
