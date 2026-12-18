# ADR 0005: Module Communication Strategy

- **Status:** Accepted
- **Date:** December 2026
- **Decision area:** Communication between business modules

## Context

PayLink is organized as a modular monolith containing business modules such as Payments, Wallet, Fees, Fraud, Biller Integration, Catalog, Notifications, and Reconciliation.

These modules need to communicate while maintaining clear boundaries and avoiding unnecessary dependencies.

Some operations require an immediate response, such as checking a wallet balance or obtaining a fee quote. Other operations, such as sending notifications and processing reconciliation events, can happen asynchronously.

We therefore need a communication strategy that supports both types of interaction.

## Options Considered

### Option 1: Direct Access to Other Modules' Repositories

Modules could communicate by directly accessing the repositories and database entities belonging to other modules.

**Advantages:**

- Straightforward to implement initially.
- Avoids creating additional communication interfaces.
- Allows direct access to required data.

**Disadvantages:**

- Creates tight coupling between modules.
- Exposes internal implementation details.
- Changes to one module's database structure can break other modules.
- Makes module ownership and independent testing more difficult.

### Option 2: Public Java Interfaces for All Communication

Each module could expose public Java interfaces, and other modules would call those interfaces whenever they need information or functionality.

**Advantages:**

- Establishes clear module boundaries.
- Hides internal repositories and implementation details.
- Allows modules to change their internal implementation without affecting callers.
- Provides straightforward synchronous communication within the same application.

**Disadvantages:**

- The caller waits for the receiving module to finish.
- A slow or unavailable operation can delay the calling workflow.
- Not ideal for background activities that do not need an immediate response.

### Option 3: Message-Based Communication for All Interactions

All modules could communicate by publishing and consuming messages through RabbitMQ.

**Advantages:**

- Reduces direct dependencies between modules.
- Supports asynchronous processing.
- Allows consumers to process events independently.

**Disadvantages:**

- Adds messaging complexity to operations that require immediate responses.
- Requires handling message delivery, duplicate messages, failures, and eventual consistency.
- Makes simple synchronous operations harder to implement and debug.

### Selected Approach: Hybrid Communication

PayLink uses public Java interfaces for synchronous module communication and RabbitMQ for asynchronous event-driven workflows.

This combines the simplicity of in-process calls with the decoupling benefits of messaging where asynchronous processing is appropriate.

## Decision

We selected a **hybrid communication strategy**.

### 1. Synchronous Communication Through Public Interfaces

Modules expose public APIs that other modules can use without accessing their internal repositories or implementation classes.

Examples include:

- Payments obtains a fee quote through the Fees module's public API.
- Payments uses the Wallet module's public API to reserve or release funds.
- Payments uses the Fraud module's public API to evaluate payment risk.
- Payments uses the Catalog module's public API to validate biller and service information.

A module must not directly access another module's repositories or modify its entities.

### 2. Asynchronous Communication Through RabbitMQ

RabbitMQ is used for workflows that do not require an immediate response.

Examples include:

- Payment-related events consumed by Notifications to send customer notifications.
- Relevant business events consumed by Reconciliation for reconciliation processing.

The publisher and consumer communicate through defined event contracts rather than depending directly on each other's internal implementation.

## Consequences

**Positive consequences:**

- Modules have clear and enforceable communication boundaries.
- Synchronous business operations remain simple and execute within the application.
- Notifications and Reconciliation can process events asynchronously.
- Internal repository changes are less likely to affect other modules.
- The architecture avoids using a message broker for every operation.

**Negative consequences:**

- Public interfaces and event contracts must be maintained as modules evolve.
- RabbitMQ introduces infrastructure and operational complexity.
- Asynchronous processing introduces eventual consistency.
- Consumers must safely handle duplicate delivery and processing failures.
- Developers must distinguish synchronous operations from asynchronous workflows carefully.

## Constraints

- Modules must communicate through public APIs rather than accessing another module's repositories.
- RabbitMQ is used for asynchronous workflows, not as a replacement for every synchronous call.
- Event consumers must account for duplicate message delivery and processing failures.
- Module interfaces and event contracts must be documented and tested.
