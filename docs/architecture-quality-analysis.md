# Architecture Quality Analysis

## 1. Performance

PayLink uses a modular monolithic architecture with Spring Boot and SQL Server for its core business operations. Keeping related operations within one application reduces communication overhead compared with deploying every module as a separate microservice.

For financial operations, wallet updates are protected by database transactions and pessimistic locking. This helps prevent concurrent payments from spending the same available balance. However, locking can introduce contention when multiple payments target the same wallet.

Biller communication is performed outside the wallet reservation transaction. This avoids holding database locks while waiting for external services, which may respond slowly or time out.

RabbitMQ supports asynchronous processing for operations such as notifications and reconciliation. This prevents non-critical background work from unnecessarily delaying the main payment flow.

## 2. Availability

PayLink must handle failures in external billers and supporting services without compromising financial correctness.

The payment lifecycle distinguishes between confirmed failures and uncertain outcomes. If a biller times out or its response cannot be confirmed, the payment is treated as `UNKNOWN` rather than immediately marked as failed. The wallet hold is retained until the outcome can be resolved, preventing premature fund release or duplicate charging.

RabbitMQ decouples notification and reconciliation processing from the main payment flow. Temporary failures in these background processes should not directly change the financial outcome of a payment.

The architecture also uses idempotency mechanisms to protect against duplicate payment requests and callbacks. These mechanisms reduce the risk of repeating financial operations when clients or external providers retry requests.

Availability still depends on the underlying application, SQL Server, RabbitMQ, and external biller services. The modular monolith does not provide independent deployment or failure isolation between its internal modules. These are limitations to consider if the system grows.

## 3. Modifiability

The modular monolith separates responsibilities into modules such as Accounts & Wallet, Payments, Fees & Commissions, Fraud Checks, Catalog, Biller Integration, Notifications, and Reconciliation.

Each module owns its business responsibilities and exposes interfaces for other modules to use. This reduces direct dependencies on internal implementations and makes individual modules easier to change.

The architecture also uses design patterns to support extension:

- **Strategy:** New fee calculation policies can be introduced without rewriting the payment flow.
- **State:** Payment lifecycle behavior is organized around payment states and transitions.
- **Chain of Responsibility:** Fraud rules can be added or changed independently.
- **Adapter:** New biller protocols can be integrated behind a common interface.
- **Factory:** The appropriate biller adapter can be selected without adding provider-specific selection logic to the payment module.

For example, adding a new biller should primarily require implementing its adapter and registering it with the adapter factory, rather than changing the core payment orchestration logic.

## 4. Overall Assessment

The selected architecture balances implementation simplicity with separation of responsibilities. It avoids the operational complexity of deploying multiple microservices while retaining modular boundaries and asynchronous communication where useful.

Its main trade-offs are shared deployment and infrastructure, possible database contention, and the fact that internal modules do not have independent failure boundaries. These limitations are acceptable for the current project scope but should be reconsidered if PayLink's workload or operational requirements increase.
