# PayLink — Design Patterns and TDD Evidence

This document describes the five design patterns used in PayLink, the problems they address, the AI-assisted implementation approach, the team's critique, and their final repository mapping.

**Evidence note:** Some original pre-refactoring source code and exact AI prompt transcripts were not retained in the supplied repository ZIP. Reconstructed prompts and answers are explicitly identified as summaries, not verbatim transcripts. Historical code snippets should be retrieved from Git history where available.

## 1. Strategy Pattern — Fees and Commissions

### Problem

PayLink supports different fee-calculation rules. Implementing all fee algorithms inside one large service with multiple conditional branches would make the system harder to extend, test, and maintain.

For example, fixed fees, percentage-based fees, and tiered fees use different calculation algorithms.

The Strategy pattern allows each calculation algorithm to be implemented independently behind a common interface.

### Code before

The initial fee-calculation approach required the service to determine which calculation rule to execute.

The historical pre-refactoring source snippet should be retrieved from the Git commit immediately before the Strategy implementations were introduced. The original source is not included in the supplied ZIP, so an invented historical code sample is not presented as the original implementation.

### AI refactoring prompt

_Reconstructed summary, not a verbatim transcript:_

"Inspect the existing PayLink fee module and requirements. Refactor fee calculation so fixed, percentage-based, and tiered rules are represented by separate Strategy implementations behind a common interface. Keep financial calculations using BigDecimal, preserve existing behavior, avoid changing Payment Processing, and add tests for each strategy and its selection behavior. Report the changed files and test results."

### AI answer

_Reconstructed summary:_

The implementation separates fee-calculation algorithms into individual strategy implementations. The fee service delegates calculation to the selected strategy instead of containing all fee algorithms in one conditional structure.

The repository contains implementations for fixed, percentage-based, and tiered fee calculations, together with fee-module tests.

### Critique of the AI answer

- The Strategy abstraction is appropriate because fee algorithms can vary independently.
- Fee selection must be deterministic.
- Missing or duplicate strategy registrations must not silently select an arbitrary implementation.
- Financial calculations should use BigDecimal and explicit rounding rules.
- Fee strategies should calculate fee information; they should not directly modify wallet balances or payment states.

### Final implementation

The final implementation separates the calculation algorithms and allows the fee module to select the required strategy.

### Repository mapping

- `src/main/java/com/paylink/paylink/fees/`
- `src/main/java/com/paylink/paylink/fees/strategy/`
- `src/test/java/com/paylink/paylink/fees/`

---

## 2. State Pattern — Payment Lifecycle Coordination

### Problem

A payment passes through several lifecycle states:

- `Initiated`
- `Rejected`
- `FundsHeld`
- `SentToBiller`
- `Completed`
- `Failed`
- `Unknown`

Not every transition is valid. For example, a payment should not be completed twice, and an uncertain biller outcome must not cause funds to be released prematurely.

The system needs to control state transitions and ensure that the corresponding financial operations are performed safely.

### Code before

The earlier payment implementation used simpler payment status handling before lifecycle history, guarded transitions, and Unknown-payment recovery were introduced.

The exact historical code should be retrieved from Git history. The supplied ZIP does not contain the previous source version.

### AI prompt

_Reconstructed summary, not a verbatim transcript:_

"Review the current PayLink payment lifecycle against the requirements. Enforce only valid conditional state transitions, record every transition with its timestamp and cause, and ensure wallet release or capture is consistent with the transition. Prevent duplicate biller outcomes from moving money twice. Keep Unknown payments reserved and resolve them only through bounded, read-only status queries. Never resubmit the original payment. Add failure-window and concurrency tests."

### AI answer

_Reconstructed summary:_

The implementation coordinates payment transitions through the payment-processing module and persistence/result-handler classes.

Conditional database updates guard lifecycle transitions. Payment history is written with state changes, and financial operations are coordinated transactionally.

The Unknown-payment recovery service performs bounded read-only status queries instead of resubmitting the original payment.

### Critique of the AI answer

- The lifecycle needs strict transition validation because invalid transitions can cause financial inconsistencies.
- Payment state, history, and financial operations must be handled consistently.
- Duplicate results must not cause duplicate wallet operations.
- A timeout does not prove that a payment failed.
- Releasing a wallet hold or resubmitting a payment without authoritative evidence would be unsafe.

**Pattern qualification:** The current implementation uses state values and guarded conditional transitions. It should be described as lifecycle-state coordination or a State-related design, not as a textbook GoF State implementation with one polymorphic class for every state unless those classes exist in the final code.

### Final implementation

The payment lifecycle is coordinated by payment-processing services and persistence components. Lifecycle history and Unknown-payment recovery support safe handling of interrupted processing.

Relevant implementation classes include:

- `JdbcPaymentStore`
- `JdbcPaymentResultHandler`
- `UnknownPaymentRequeryService`

### Repository mapping

- `src/main/java/com/paylink/paylink/payments/`
- `src/main/java/com/paylink/paylink/payments/persistence/`
- `src/main/resources/db/migration/`
- `src/test/java/com/paylink/paylink/payments/`

---

## 3. Chain of Responsibility — Fraud Checks

### Problem

Before a payment is allowed to reserve wallet funds, it must pass several independent fraud checks.

Examples include:

- Single-payment amount limits.
- Daily transaction limits.
- Velocity-based restrictions.

Putting all rules into one large validation method would make the code difficult to extend and test.

The Chain of Responsibility pattern allows each rule to be represented as an independent handler. The handlers process the request in a defined sequence and can reject it when a rule is violated.

### Code before

Fraud checks were introduced as a Phase 2 feature. There was no confirmed earlier fraud-rule implementation to refactor.

The comparison is therefore between the payment flow before the Fraud module was integrated and the current flow containing a chain of independent fraud handlers.

### AI prompt

_Reconstructed summary, not a verbatim transcript:_

"Implement fraud validation as a Chain of Responsibility in the existing modular-monolith architecture. Create independent handlers for the required single-payment, daily-limit, and velocity rules. Define deterministic ordering and a clear allow/reject result. Integrate the chain before wallet reservation, avoid changing unrelated modules, and add focused tests. Preserve unresolved requirement ambiguities instead of choosing business semantics without approval."

### AI answer

_Reconstructed summary:_

The implementation introduces independent fraud-rule handlers coordinated through a chain. Payment Processing invokes the chain before reserving wallet funds.

The implementation documents unresolved policy ambiguities and fails closed when required policy configuration is unresolved.

### Critique of the AI answer

- The Chain of Responsibility pattern is suitable because fraud rules can be independently implemented and tested.
- Handler ordering must be explicit and deterministic.
- A required fraud rule must not be silently skipped if it cannot be evaluated.
- The chain should stop processing when a rule rejects the payment.
- The fraud module should not directly modify wallet balances.

The requirements still contain ambiguities involving whether daily limits include fees, velocity-window semantics, and the daily time-zone boundary. These must not be presented as approved policy decisions.

### Final implementation

The Fraud module contains independent validation handlers and integrates them into the payment flow before wallet reservation.

### Repository mapping

- `src/main/java/com/paylink/paylink/fraud/`
- `src/main/java/com/paylink/paylink/payments/`
- `src/main/resources/db/migration/`
- `src/test/java/com/paylink/paylink/fraud/`
- `src/test/java/com/paylink/paylink/payments/`

---

## 4. Adapter Pattern — Biller Integration

### Problem

PayLink communicates with three external billers: ElectroCo, AquaCo, and TopUpNet.

Each biller uses a different communication protocol and request/response structure.

If Payment Processing directly handled every provider's protocol, it would become tightly coupled to external APIs. Adding or changing a biller would require changes to the core payment logic.

The Adapter pattern provides a common internal interface while translating provider-specific requests and responses.

### Code before

The exact pre-Adapter implementation is not included in the supplied ZIP.

The historical source should be retrieved from the commit immediately before the common biller contract and concrete adapters were introduced. A guessed switch statement should not be presented as historical code.

### AI prompt

_Reconstructed summary, not a verbatim transcript:_

"Inspect the biller integration requirements and existing code. Introduce a common biller gateway contract for inquiry, payment, and read-only payment-status checks. Implement provider-specific adapters for ElectroCo REST/JSON, AquaCo XML/SOAP-style HTTP, and TopUpNet REST with asynchronous callbacks. Normalize provider results into shared DTOs. A biller timeout must produce an uncertain result rather than a confirmed failure, and the adapter must not retry payment submission. Add adapter tests."

### AI answer

_Reconstructed summary:_

The integration module provides common biller contracts and concrete adapters.

Each adapter translates provider-specific requests and responses into the internal PayLink representation. Payment Processing communicates through the common integration contract rather than depending on provider-specific protocols.

Timeouts are treated as uncertain outcomes and do not cause the adapter to blindly retry a payment submission.

### Critique of the AI answer

- Adapter is appropriate because it isolates provider-specific protocols.
- The adapter must not own wallet or payment-state transitions.
- A timeout must not automatically be translated into a confirmed failure.
- Provider-specific API changes should remain within the integration boundary.
- The ElectroCo v2 change should not require modifications to unrelated business modules.

### Final implementation

The integration module contains the common biller contracts and provider-specific adapters for the supported billers.

The implementation isolates REST/JSON and XML-based communication details from the payment-processing module.

### Repository mapping

- `src/main/java/com/paylink/paylink/integration/adapter/`
- Mock biller implementation under `mocks/`
- Integration tests under `src/test/java/com/paylink/paylink/integration/`

---

## 5. Factory Pattern — Biller Adapter Selection

### Problem

Payment Processing needs to select the correct biller adapter based on the biller code.

Without a Factory, the payment service could contain multiple conditional branches to select each provider's implementation.

This would make adding new billers more difficult and increase coupling between Payment Processing and Biller Integration.

The Factory pattern centralizes adapter selection.

### Code before

The historical pre-Factory adapter-selection code is not included in the supplied ZIP.

The exact earlier implementation should be retrieved from Git history rather than inventing an old code sample.

### AI prompt

_Reconstructed summary, not a verbatim transcript:_

"Create a small factory that receives the registered BillerAdapter implementations and indexes them by billerCode. The factory should return the adapter for a requested biller. Reject unknown or null codes clearly and fail fast when duplicate biller codes are registered. Keep the implementation compatible with Spring dependency injection and add tests for normal selection, unknown codes, and duplicate registrations."

### AI answer

_Reconstructed summary:_

`BillerAdapterFactory` receives the available adapter implementations and builds a lookup structure keyed by biller code.

The factory returns the appropriate adapter when requested. Unknown or null biller codes are rejected, and duplicate registrations fail during initialization rather than silently overwriting an existing adapter.

### Critique of the AI answer

- Factory centralizes adapter selection and keeps provider-specific branching out of Payment Processing.
- Duplicate adapter registrations must fail fast.
- The factory should not perform HTTP requests or contain provider-specific business rules.
- Spring bean registration must be configured correctly so all required adapters are available when the factory is initialized.

### Final implementation

`BillerAdapterFactory` selects the appropriate adapter based on the requested biller code.

This allows the integration module to support additional billers without adding provider-specific selection logic to Payment Processing.

### Repository mapping

- `src/main/java/com/paylink/paylink/integration/adapter/BillerAdapterFactory.java`
- Concrete adapter implementations in the same integration area.
- Adapter-selection tests under the integration test package.

---

## 6. Pattern-to-Repository Mapping

| Pattern                              | Module               | Repository location                                                       |
| ------------------------------------ | -------------------- | ------------------------------------------------------------------------- |
| Strategy                             | Fees and Commissions | `src/main/java/com/paylink/paylink/fees/` and `fees/strategy/`            |
| State-related lifecycle coordination | Payment Processing   | `src/main/java/com/paylink/paylink/payments/` and `payments/persistence/` |
| Chain of Responsibility              | Fraud Checks         | `src/main/java/com/paylink/paylink/fraud/`                                |
| Adapter                              | Biller Integration   | `src/main/java/com/paylink/paylink/integration/adapter/` and `mocks/`     |
| Factory                              | Biller Integration   | `src/main/java/com/paylink/paylink/integration/adapter/`                  |

## 7. TDD Evidence

The repository's existing TDD records include the following test and implementation commit pairs.

The ZIP supplied for review did not include `.git`, so the commit sequence must be verified against the remote repository before submission.

| Feature                          | Test commit (recorded red) | Implementation commit(s) (recorded green) |
| -------------------------------- | -------------------------- | ----------------------------------------- |
| Biller Catalog REST endpoints    | `643582a`                  | `c276c1d`                                 |
| Catalog HTTP validation          | `5487816`                  | `bd582f5`                                 |
| Catalog thread safety            | `e5724da`                  | `eef67a7`                                 |
| Catalog SQL persistence          | `760cd0a`                  | `d60a1ae`                                 |
| BillerCatalogService             | `cd56191`                  | `96084ab`                                 |
| Callback receiver                | `93c7cec`                  | `6774aff`                                 |
| Callback endpoint                | `ff0fce2`                  | `6b5e47e`                                 |
| Callback hardening/tampering     | `6c6a23d`                  | `e7409b0`, `6b8e352`                      |
| Reconciliation rules             | `80c350f`                  | `330168b`                                 |
| Settlement CSV parser            | `22c638f`                  | `fda2a40`                                 |
| Settlement importer              | `0b20771`                  | `aa042d2`                                 |
| Settlement upload endpoint       | `d9c3b31`                  | `093da06`                                 |
| Discrepancy database persistence | `7943869`                  | `9cfb3bd`                                 |
| SMS/Email/Push backoff           | `2977025`, `d4f994e`       | `c5bc588`, `57675b2`                      |
| Notification sender bean         | `c292407`                  | `c3d865f`                                 |
| RabbitMQ consumer                | `a3f0cb6`                  | `8374a5c`                                 |

For the final submission, verify at least three examples in GitHub. Each example should show:

1. The test being committed before the implementation.
2. The test failing before the implementation.
3. The implementation being committed.
4. The test passing after implementation.
5. A cleanup/refactoring commit where applicable.

A list of commit hashes alone is not sufficient evidence unless the commit contents and sequence are checked.
