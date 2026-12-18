# ADR 0006: Database and Module Data Ownership

- **Status:** Accepted
- **Date:** December 2026
- **Decision area:** Database architecture and data ownership

## Context

PayLink contains multiple business modules, including Payments, Wallet, Fees, Fraud, Catalog, Biller Integration, Notifications, and Reconciliation.

These modules need to store and retrieve business data. However, unrestricted access to shared data can create tight coupling and make changes difficult.

We need a data ownership strategy that preserves module boundaries while remaining practical for a modular monolith.

## Options Considered

### Option 1: Shared Database with Unrestricted Access

All modules would use the same database and could freely access or modify tables belonging to other modules.

**Advantages:**

- Simple initial implementation.
- Direct access to data without additional interfaces.
- Straightforward database deployment.

**Disadvantages:**

- Modules become tightly coupled to each other's database structures.
- One module can accidentally modify another module's data.
- Database changes can affect multiple modules.
- Business rules may be bypassed when modules modify data directly.

### Option 2: Single Database with Module-Level Data Ownership — Selected

The application uses one SQL Server database, but each module owns its business entities, repositories, and data-access logic.

Other modules must use the owning module's public API rather than accessing its repositories or modifying its data directly.

**Advantages:**

- Keeps deployment and database infrastructure relatively simple.
- Preserves clear ownership of business data.
- Prevents modules from depending directly on internal persistence implementations.
- Allows module internals to evolve with fewer effects on other modules.

**Disadvantages:**

- Requires developers to enforce ownership boundaries consistently.
- Modules must expose suitable APIs when other modules need their data.
- Database-level transactions may still involve multiple modules, requiring careful coordination.

### Option 3: Separate Database for Every Module

Each module would own and operate a completely separate database.

**Advantages:**

- Strong database-level isolation.
- Each module can change its database structure independently.
- Supports future independent deployment and scaling.

**Disadvantages:**

- Adds database infrastructure and configuration.
- Makes cross-module queries and workflows more complicated.
- Requires additional coordination for operations involving multiple modules.
- Introduces distributed consistency and transaction challenges.
- Adds unnecessary complexity for the current modular monolith architecture.

## Decision

We selected **one SQL Server database with module-level data ownership**.

The application uses a shared database, but each module is responsible for its own business data and persistence logic.

For example:

- Wallet owns wallet-related entities and repositories.
- Payments owns payment-related entities and repositories.
- Fees owns fee-related entities and repositories.
- Fraud owns fraud-related entities and repositories.
- Catalog owns biller and service catalog data.
- Biller Integration owns its integration-specific persistence responsibilities.
- Notifications and Reconciliation own their respective processing and persistence responsibilities.

Other modules must not directly access these internal repositories or modify another module's entities. They must communicate through the owning module's public interfaces.

Database migrations are managed through Flyway as part of the application.

## Consequences

**Positive consequences:**

- Each module has clear responsibility for its business data.
- Internal persistence changes are less likely to break other modules.
- The system retains a simple database deployment model.
- Module boundaries are enforced at the application architecture level.
- The design remains compatible with the modular monolith architecture.

**Negative consequences:**

- Developers must avoid direct cross-module repository access.
- Cross-module operations require carefully designed interfaces.
- Changes involving multiple modules may require coordinated transactions or asynchronous processing.
- A shared database remains a common infrastructure dependency and failure point.

## Constraints

- Each module owns its entities, repositories, and business data-access logic.
- Modules must not directly use another module's repositories.
- Modules must access another module's business functionality through its public API.
- Database migrations must be managed consistently through Flyway.
- A shared database does not imply unrestricted access to all module data.
