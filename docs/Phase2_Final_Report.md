# PayLink — Phase 2 Final Report

## 1. Introduction

PayLink is a digital bill-payment and wallet backend designed for the Egyptian market. It allows customers and agents to manage wallet funds, inquire about bills, and pay utility and mobile services through external billers.

Phase 2 extends the Phase 1 requirements into a Java and Spring Boot application. The main engineering goals are financial correctness, safe handling of uncertain external outcomes, idempotency, clear module ownership, extensible biller integration, and reliable deployment.

## 2. Architecture Overview

### 2.1 Selected Architecture: Modular Monolith

PayLink uses a **Modular Monolith architecture with event-driven supporting workflows**.

The application is implemented as one Spring Boot application and one Maven project. Business responsibilities are separated into Java modules/packages, but the modules are not independently deployed microservices.

The system uses:

- Java 21 and Spring Boot.
- Maven for dependency and build management.
- Microsoft SQL Server as the relational database.
- Flyway for database schema migrations.
- RabbitMQ for asynchronous messaging.
- Docker Compose for local deployment.

This architecture was selected because it provides clear separation of responsibilities without introducing the deployment and operational complexity of multiple independent services.

The main trade-off is that modules share the same application runtime and database infrastructure. Therefore, module boundaries must be enforced through package structure, public interfaces, and tests.

### 2.2 Main Modules and Responsibilities

| Module               | Responsibility                                                                           |
| -------------------- | ---------------------------------------------------------------------------------------- |
| Accounts and Wallet  | Customer accounts, wallet balances, reservations, releases, and financial operations     |
| Biller Catalog       | Biller and service definitions, required fields, supported operations, and validation    |
| Payment Processing   | Payment orchestration, idempotency, lifecycle transitions, and payment history           |
| Biller Integration   | Communication with external billers, provider-specific adapters, timeouts, and callbacks |
| Fees and Commissions | Fee calculation strategies and commission-related calculations                           |
| Fraud Checks         | Validation of payment requests against fraud rules                                       |
| Notifications        | Asynchronous delivery of customer notifications                                          |
| Reconciliation       | Settlement processing, comparison, and discrepancy reporting                             |

Each module is responsible for its own business logic and data access. Other modules should communicate through public interfaces rather than directly accessing internal repositories.

### 2.3 Module Communication

PayLink uses two communication approaches:

**Synchronous communication**

Public Java interfaces are used when a module needs an immediate response from another module. Examples include obtaining a fee quote, validating biller information, and reserving wallet funds.

**Asynchronous communication**

RabbitMQ is used to support event-driven workflows, particularly Notifications and Reconciliation. These operations do not need to block the main payment request.

This hybrid approach keeps critical payment operations straightforward while allowing supporting workflows to execute independently.

### 2.4 Database Ownership

The system uses one SQL Server database with logical data ownership assigned to individual modules.

Each module owns its entities, repositories, and business rules. Other modules should use the owning module's public API instead of directly modifying its data.

Flyway manages database migrations and schema evolution.

### 2.5 External Biller Integrations

PayLink integrates with three mock billers:

| Biller    | Integration approach                              |
| --------- | ------------------------------------------------- |
| ElectroCo | REST/JSON API, including the API v2 change        |
| AquaCo    | XML-based SOAP-style integration                  |
| TopUpNet  | REST/JSON integration with asynchronous callbacks |

The Adapter pattern isolates provider-specific communication details from the payment-processing module. The Factory pattern selects the correct adapter based on the biller code.

A timeout does not automatically mean that a payment failed. When the biller's outcome is uncertain, the payment must be treated as `Unknown`, and the wallet hold must remain until the outcome can be established.

## 3. Payment Processing and Financial Integrity

### 3.1 Payment Flow

The main payment flow follows these steps:

1. The API receives a payment request and validates its input and idempotency key.
2. Payment Processing validates the biller/service information.
3. The Fees module calculates the applicable fee.
4. Fraud checks evaluate the payment before funds are reserved.
5. The Wallet module reserves the total required amount.
6. The reservation transaction commits before the external biller request is made.
7. Payment Processing calls the selected biller adapter.
8. A confirmed successful result completes the payment.
9. A confirmed failure releases the reserved funds.
10. An uncertain result moves the payment into the `Unknown` state while retaining the wallet hold.

External biller communication is performed outside the wallet-reservation database transaction. This avoids keeping a database transaction open while waiting for an external HTTP request.

### 3.2 Payment Lifecycle

The payment lifecycle includes the following states:

- `Initiated`
- `Rejected`
- `FundsHeld`
- `SentToBiller`
- `Completed`
- `Failed`
- `Unknown`

The implementation records payment status history and transition causes. Conditional transitions and transactional financial operations help prevent duplicate processing.

### 3.3 Unknown Payment Recovery

A biller timeout may occur even if the biller has processed the payment. Therefore, the system does not immediately release funds or submit the original payment again.

Instead, the Unknown-payment recovery process uses the biller's read-only status endpoint. It performs bounded status checks and applies confirmed outcomes through the payment result-handling process.

The current implementation interprets the 1-, 5-, and 15-minute retry values as delays between checks. This is an implementation interpretation because the requirement does not explicitly specify whether the values are intervals or elapsed offsets from entering the Unknown state.

### 3.4 Fraud Checks

Fraud validation is integrated before wallet reservation using a Chain of Responsibility structure.

The fraud rules include single-payment limits, daily limits, and velocity-based checks.

Some policy details remain ambiguous in the requirements, including whether daily limits include fees, the exact velocity-window semantics, and the daily time-zone boundary. These ambiguities are documented rather than silently treated as approved business rules.

## 4. Design Pattern Catalogue

Five design patterns or pattern-based structures are used in PayLink:

| Pattern                              | Module               | Purpose                                                        |
| ------------------------------------ | -------------------- | -------------------------------------------------------------- |
| Strategy                             | Fees and Commissions | Supports different fee-calculation algorithms                  |
| State-related lifecycle coordination | Payment Processing   | Controls valid payment transitions and their financial effects |
| Chain of Responsibility              | Fraud Checks         | Applies independent fraud rules in sequence                    |
| Adapter                              | Biller Integration   | Isolates provider-specific communication protocols             |
| Factory                              | Biller Integration   | Selects the correct biller adapter                             |

The detailed explanations, implementation mapping, AI-assisted development notes, and TDD evidence are provided in `docs/design-patterns-and-tdd.md`.

The payment lifecycle implementation uses state values and guarded conditional transitions. It is therefore described accurately as lifecycle-state coordination rather than claiming a textbook GoF State implementation with a separate class for every state.

## 5. Testing and TDD Evidence

### 5.1 Test Coverage

The repository includes tests for payment processing, wallet operations, fees, fraud checks, biller integration, callback idempotency, Notifications, and Reconciliation.

The project includes automated tests for the eight required hard-case categories:

| #   | Hard Case                   | Expected Result                                                                           |
| --- | --------------------------- | ----------------------------------------------------------------------------------------- |
| 1   | Duplicate payment request   | Idempotency prevents duplicate payment creation and rejects conflicting reuse of a key    |
| 2   | ElectroCo takes 12 seconds  | Timeout is treated as uncertain; funds remain held and payment is not blindly resubmitted |
| 3   | AquaCo refuses payment      | Confirmed refusal safely releases reserved funds                                          |
| 4   | Concurrent wallet payments  | Wallet locking and conditional operations prevent overspending                            |
| 5   | SMS provider outage         | Notification failure is retried or contained without reversing payment outcome            |
| 6   | Duplicate TopUpNet callback | Callback idempotency prevents duplicate financial processing                              |
| 7   | Settlement discrepancy      | Reconciliation records the discrepancy without silently modifying financial state         |
| 8   | Adding a new biller         | Adapter and Factory structures allow extension without changing payment orchestration     |

The exact test class and method for each case should be verified against the final test sources.

### 5.2 Recorded Verification Results

The latest recorded coding-agent verification reported:

- 35 focused tests passed.
- 334 tests passed in the full Maven verification.
- Zero reported test failures.
- Zero reported test errors.
- 87.6% overall JaCoCo line coverage.
- `git diff --check` completed successfully.

These figures are recorded development results and should be confirmed by running the build on the final submitted commit.

The reported 87.6% is overall line coverage. It should not be described as domain-logic-only coverage unless the final JaCoCo report confirms that scope.

Selected database-oriented tests use H2. A successful H2 test run does not replace verification against the actual SQL Server database.

### 5.3 Test-Driven Development

The repository's TDD documentation records test-first and implementation commit pairs for features including:

- Biller Catalog endpoints and persistence.
- Callback processing and hardening.
- Reconciliation rules.
- Settlement CSV processing.
- Notification retry behavior.
- RabbitMQ consumers.

The commit sequence should be verified in GitHub to confirm that the tests were committed first, followed by implementation and cleanup.

## 6. ElectroCo API v2 Change Request

The Adapter architecture isolates ElectroCo's provider-specific API from the rest of the application.

The API v2 change is intended to remain within the Biller Integration boundary. Payment Processing, Wallet, Fees, and other business modules should continue using the common biller contract without requiring provider-specific modifications.

The exact changed-file list must be taken from the ElectroCo v2 commit or pull request. It should be included here after checking the Git history.

The required evidence is:

- The exact files changed for ElectroCo v2.
- Confirmation that the changes are limited to the integration boundary and associated mock/test files.
- A successful test demonstrating that the v2 adapter works.
- Confirmation that unrelated business modules were not modified.

## 7. CI/CD and Deployment

The repository includes a GitHub Actions workflow, Docker configuration, and Docker Compose setup.

The intended pipeline is responsible for:

1. Building the application.
2. Running automated tests.
3. Reporting code coverage.
4. Building Docker images.
5. Deploying the full stack on the main branch.
6. Performing a health check after deployment.
7. Providing a documented rollback procedure.

The final pipeline must be checked to confirm that linting, image building, main-branch deployment, and health-check steps are actually implemented and working.

The local deployment uses Docker Compose to run the application and its supporting infrastructure, including SQL Server and RabbitMQ, together with the mock billers.

A successful pipeline run on the final `main` commit should be used as the deployment evidence.

## 8. Architecture Quality Analysis

The selected architecture was evaluated against performance, availability, and modifiability.

### 8.1 Performance

The Modular Monolith avoids unnecessary network communication between internal modules because synchronous calls occur within the same application process.

External biller requests are made after the wallet reservation transaction commits, reducing the time database locks are held.

Pessimistic wallet-row locking protects financial correctness under concurrent requests, although it can create contention when many payments target the same wallet.

RabbitMQ moves non-critical notification and reconciliation work away from the main payment request.

### 8.2 Availability

Idempotency, callback ownership controls, bounded status checks, and conservative Unknown-payment handling reduce the risk of duplicate financial operations.

However, the application, SQL Server, and RabbitMQ are shared infrastructure dependencies. A failure in one of these components may affect multiple modules.

### 8.3 Modifiability

Module boundaries and public interfaces reduce coupling between business responsibilities.

Strategy isolates fee calculation rules, Chain of Responsibility isolates fraud checks, and Adapter and Factory isolate external biller integrations.

The shared runtime and database still require careful module ownership and integration testing when changes are introduced.

The separate architecture quality analysis is available in `docs/architecture-quality-analysis.md`.

## 9. Deployment Comparison

The deployment comparison evaluates three options:

1. Local Docker Compose.
2. Cloud virtual machine.
3. Managed container service.

Local Docker Compose is the simplest option for academic development and demonstration. It provides a repeatable environment with limited infrastructure cost but does not provide production-grade high availability by itself.

A cloud virtual machine provides more control over the runtime and networking, but requires the team to manage operating-system updates, monitoring, backups, and deployment configuration.

A managed container service reduces infrastructure-management responsibilities and supports easier scaling, but introduces additional configuration and potentially higher operating costs.

The comparison is qualitative because no specific cloud provider, region, VM size, or workload profile was selected. The detailed comparison is available in `docs/deployment-comparison.md`.

## 10. AI-Assisted Development and Lessons Learned

AI tools were used throughout the development process to assist with requirements analysis, implementation, test creation, code review, and documentation.

The main areas where AI helped included:

- Generating initial implementation structures.
- Creating unit and integration tests.
- Identifying edge cases in payment processing.
- Reviewing transaction boundaries and concurrency behavior.
- Improving error handling and recovery logic.
- Drafting technical documentation.

However, AI-generated output required review and correction.

Examples include:

- Unsupported assumptions in generated acceptance criteria were removed during requirements refinement.
- Payment recovery needed explicit safeguards against resubmitting payments with uncertain biller outcomes.
- Fraud policy ambiguities were documented instead of allowing AI to choose unapproved business rules.
- An independent review identified two failure windows in Unknown-payment status checking. The implementation was subsequently revised to use expiring claims and staged biller responses, with regression tests reported by the coding agent.

The prompt log in `docs/prompt-log.md` records the development interactions and identifies reconstructed prompt summaries where exact original transcripts were not retained.

The team reviewed AI suggestions rather than accepting generated code automatically. The final prompt-log count should be checked to ensure that it contains at least five new Phase 2 entries and at least five genuinely rejected or corrected suggestions with reasons.

## 11. Limitations and Remaining Verification

The following items require final verification before claiming complete compliance:

1. OpenAPI documentation must be available through a verified generated specification endpoint.
2. The CI/CD workflow must demonstrate linting, tests, coverage, image building, main-branch deployment, health checks, and rollback.
3. The complete Docker Compose stack must be tested against SQL Server and RabbitMQ.
4. The exact ElectroCo v2 changed-file list must be taken from Git history.
5. The TDD commit sequence must be verified for at least three features.
6. Domain-logic coverage must be confirmed above 70% from the final pipeline report.
7. The final demo must show successful payment, failed payment with funds released, and pipeline deployment.

These items are listed explicitly to distinguish implemented functionality from evidence that still needs to be collected.

## 12. Conclusion

PayLink demonstrates a Modular Monolith backend with clearly separated business responsibilities, wallet reservation before external biller communication, idempotent payment processing, conservative handling of uncertain biller outcomes, extensible provider integration, and asynchronous Notifications and Reconciliation workflows.

The main architectural decisions prioritize financial correctness, maintainability, and manageable deployment complexity.

The remaining work is focused on final verification and submission evidence: OpenAPI, complete CI/CD proof, SQL Server and Docker Compose validation, exact ElectroCo v2 change evidence, and the final demonstration.
