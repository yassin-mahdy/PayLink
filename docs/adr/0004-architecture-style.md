# ADR 0004: Modular Monolith Architecture

- **Status:** Accepted
- **Date:** December 2026
- **Decision area:** Overall system architecture

## Context

PayLink requires several business modules, including Payments, Wallet, Fees, Fraud, Biller Integration, Catalog, Notifications, and Reconciliation.

The system must support independent module responsibilities, maintainable business logic, and asynchronous processing for Notifications and Reconciliation.

The architecture must also remain practical to develop, test, and deploy within the scope of this project.

## Options Considered

### Option 1: Independent Microservices

Each business module would be implemented and deployed as an independent service, potentially with its own database and deployment pipeline.

**Advantages:**

- Independent deployment and scaling.
- Stronger runtime isolation between services.
- Different services can evolve independently.

**Disadvantages:**

- Introduces network communication and distributed failure handling.
- Requires more deployment and infrastructure configuration.
- Makes transactions and consistency across modules more complicated.
- Adds operational complexity that is unnecessary for the current project scope.

### Option 2: Traditional Layered Monolith

The entire application would be implemented as one application with shared layers and relatively unrestricted access between components.

**Advantages:**

- Simple deployment.
- Straightforward in-process communication.
- Easier transaction management.

**Disadvantages:**

- Business responsibilities can become tightly coupled.
- Shared data access can weaken module boundaries.
- Changes in one business area can affect unrelated areas.

### Option 3: Modular Monolith with Asynchronous Messaging — Selected

The application is deployed as one Spring Boot application, organized into independent business modules with clearly defined responsibilities and public interfaces.

Synchronous communication takes place through module APIs, while Notifications and Reconciliation use RabbitMQ for asynchronous event-driven processing.

**Advantages:**

- Preserves clear business module boundaries.
- Avoids unnecessary network calls between modules.
- Simplifies deployment compared with independent microservices.
- Supports asynchronous processing where it provides value.
- Allows modules to be tested and maintained separately.

**Disadvantages:**

- Modules share the same application deployment and runtime failure boundary.
- Independent scaling and deployment are not available.
- Developers must enforce module boundaries through code organization and review.

## Decision

We selected a **Modular Monolith with Asynchronous Messaging**.

PayLink will use one Java 21 / Spring Boot application organized into business modules. Each module owns its business logic and data-access responsibilities and exposes public interfaces for communication with other modules.

RabbitMQ will be used for asynchronous communication involving Notifications and Reconciliation.

This architecture provides a balance between maintainability, simplicity, and the project's operational requirements without introducing the complexity of independently deployed microservices.

## Consequences

- The application can be built and deployed as one unit.
- Module boundaries must be enforced through package structure and public interfaces.
- Synchronous module communication avoids unnecessary internal network calls.
- RabbitMQ introduces additional infrastructure and requires handling message delivery, failures, and duplicate events.
- The shared runtime means a serious application-level failure can affect multiple modules.
- If the system grows substantially, individual modules could be extracted into services later, provided their interfaces and ownership boundaries remain well-defined.
