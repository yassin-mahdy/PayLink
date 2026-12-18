# PayLink — Phase 2 Final Report

## 1. Introduction

PayLink is a digital bill-payment platform designed for the Egyptian market. It provides customers with a centralized platform for managing wallet balances, paying bills through external billers, and tracking payment operations.

The system supports customer and agent accounts, wallet operations, biller catalog management, payment processing, external biller integrations, fee and commission calculation, fraud checks, notifications, and reconciliation.

Phase 2 extends the Phase 1 foundation into a functional, tested, and deployable system, with particular emphasis on financial correctness, modularity, integration reliability, automated testing, and deployment.

## 2. Architecture Overview

### 2.1 Architecture Style

PayLink follows a **Modular Monolith architecture with event-driven supporting workflows**.

The system is implemented as one Spring Boot application and one Maven project, with business functionality separated into independently organized modules.

The architecture uses a shared relational database (SQL Server), while maintaining logical ownership of entities, repositories, business rules, and tests within their respective modules.

RabbitMQ is used for asynchronous communication involving Notifications and Reconciliation.

This approach was selected instead of implementing every business module as an independent microservice. It reduces deployment complexity, network communication overhead, and operational effort while preserving clear module boundaries and allowing selected workflows to operate asynchronously.

### 2.2 Main Modules

| Module             | Responsibility                                                                                        |
| ------------------ | ----------------------------------------------------------------------------------------------------- |
| Accounts & Wallet  | Customer and agent accounts, wallet balances, holds, releases, and financial ledger operations.       |
| Biller Catalog     | Biller and service information, supported operations, required input fields, and payment constraints. |
| Payment Processing | Payment initiation, orchestration, idempotency, lifecycle management, and payment outcomes.           |
| Biller Integration | Communication with external billers through protocol-specific adapters.                               |
| Fees & Commissions | Calculation of fixed, percentage-based, tiered, promotional fees, and agent commissions.              |
| Fraud Checks       | Validation of payment activity against fraud rules and transaction limits.                            |
| Notifications      | Asynchronous customer notifications through supported channels.                                       |
| Reconciliation     | Comparison of internal payment records with external settlement information.                          |

### 2.3 Module Communication

Modules communicate through defined public interfaces rather than directly accessing the internal repositories of other modules.

The main communication flows are:

- Payment Processing uses Accounts & Wallet to reserve and settle funds.
- Payment Processing retrieves biller and service information from Biller Catalog.
- Payment Processing obtains fee calculations from Fees & Commissions.
- Payment Processing invokes Fraud Checks before reserving wallet funds.
- Payment Processing communicates with external providers through Biller Integration.
- Payment events are published for asynchronous processing by Notifications and Reconciliation.
- Reconciliation accesses payment information through an agreed read-only interface.

This separation limits dependencies between modules and makes individual components easier to test and modify.

### 2.4 External Biller Integrations

PayLink supports three mock billers with different communication requirements:

- **ElectroCo:** REST API using JSON.
- **AquaCo:** SOAP-style XML communication over HTTP.
- **TopUpNet:** REST API with asynchronous callbacks.

The Adapter pattern provides a consistent internal interface for these different external protocols, while the Factory pattern selects the appropriate adapter.

### 2.5 Runtime Architecture

The intended local deployment consists of:

- PayLink Spring Boot application.
- SQL Server database.
- RabbitMQ message broker.
- Three mock biller services.
- Supporting infrastructure managed through Docker Compose.

Final implementation verification must confirm that the complete Docker Compose stack starts successfully, broker-based event flows work as intended, database migrations run successfully, and health checks operate correctly.

### 2.6 Architecture Diagram

[Insert the final architecture diagram here.]

The diagram should show the client/API layer, all business modules, SQL Server, RabbitMQ, Notifications, Reconciliation, and the three external mock billers.

### 2.7 Architecture Rationale

The Modular Monolith provides a balance between maintainability and operational simplicity.

Its main advantages include:

- Clear business responsibilities and module ownership.
- Direct interface-based communication for core financial operations.
- Reduced deployment and infrastructure complexity compared with a fully distributed microservice architecture.
- Easier testing and debugging within a single application.
- Asynchronous processing for workflows that do not need to block payment processing.

The main trade-off is that modules share an application runtime and database infrastructure. Therefore, module boundaries and data ownership must be enforced through code organization and interface contracts.
