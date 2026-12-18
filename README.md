# PayLink

**A digital bill-payment and wallet backend system**

PayLink is a backend system for paying electricity, water, mobile, and
internet bills in Egypt using a digital wallet. Customers can use the
platform directly or make payments through authorized agents.

This project is developed as part of the Software Engineering Year Work
Project at Cairo University. It covers requirements engineering,
software design, implementation, testing, and a locally deployed CI/CD
pipeline.

> **Project status:** Phase 2 --- Implementation, testing, and CI/CD pipeline.

## Project Overview

PayLink provides a single platform through which customers can inquire
about and pay bills from their wallet. The backend manages wallet funds,
service fees, payment limits, duplicate requests, biller integrations,
and failed or delayed payment responses.

The main priorities are:

-   **Financial correctness:** prevent double charges and negative
    wallet balances.
-   **Reliable payment processing:** handle timeouts, callbacks,
    retries, and payment states safely.
-   **Extensibility:** isolate biller-specific integration logic.
-   **Traceability:** record money movements and administrative actions.
-   **Maintainability:** organize the backend into modules with clear
    responsibilities.

## Technology Stack

  Area                    Technology
  ----------------------- -----------------------------------------------------
  Backend language        Java 21
  Backend framework       Spring Boot (Maven)
  Database                SQL Server (Flyway migrations V1-V4; H2 for unit tests)
  Messaging               RabbitMQ (Spring AMQP)
  API documentation       OpenAPI (pending pom.xml addition)
  Containerization        Docker
  Multi-container setup   Docker Compose
  CI/CD                   GitHub Actions
  Testing                 Java unit-testing and integration-testing framework

The team has selected **Java with Spring Boot**. Specific versions and
supporting tools will be documented as the implementation setup is
finalized.

## Core Modules

  -----------------------------------------------------------------------
  Module                              Responsibility
  ----------------------------------- -----------------------------------
  Accounts and Wallet                 Customers, agents, verification
                                      levels, wallets, ledger entries,
                                      holds, top-ups, and refunds

  Biller Catalog                      Billers, services, required input
                                      fields, amount limits, and
                                      active/disabled status

  Payment Processing                  Payment lifecycle, idempotency, and
                                      orchestration

  Biller Integration                  Biller-specific adapters,
                                      protocols, timeouts, retries, and
                                      callbacks

  Fees and Commissions                Fee calculation and agent
                                      commissions

  Notifications                       SMS, email, and push notifications,
                                      including retries and templates

  Fraud Checks                        Daily-limit, velocity, and
                                      blocked-account checks

  Reconciliation                      Settlement-file comparison and
                                      difference reporting
  -----------------------------------------------------------------------

Fraud Checks and Reconciliation are additional modules identified in the
brief.

## Supported Biller Integrations

  -----------------------------------------------------------------------
  Biller            Service           Integration       Required behavior
  ----------------- ----------------- ----------------- -----------------
  ElectroCo         Electricity       REST / JSON       Inquiry by meter
                                                        number; immediate
                                                        payment
                                                        confirmation

  AquaCo            Water             SOAP-style XML    Handle slower
                                      over HTTP         responses,
                                                        different field
                                                        names and error
                                                        codes, and
                                                        rejection of
                                                        payments above
                                                        the bill amount

  TopUpNet          Mobile top-up     REST / JSON,      Handle an initial
                                      asynchronous      `accepted`
                                                        response followed
                                                        by a callback
                                                        containing
                                                        `success` or
                                                        `failed`

  NetCo             Internet          Daily batch CSV   Optional
                                                        integration:
                                                        upload a daily
                                                        payment file and
                                                        process the
                                                        result file
                                                        received the next
                                                        morning
  -----------------------------------------------------------------------

The first three billers are required. NetCo's batch integration is
optional.

## Payment Lifecycle

Every payment must be in exactly one state. Only the transitions defined
in the project brief are allowed.

``` text
Initiated
  ├── Fraud checks pass and funds are sufficient ──> FundsHeld
  └── Fraud checks fail or funds are insufficient ─> Rejected

FundsHeld
  └── Request sent to biller ──────────────────────> SentToBiller

SentToBiller
  ├── Biller confirms ─────────────────────────────> Completed
  ├── Biller refuses ──────────────────────────────> Failed
  └── No answer within timeout ────────────────────> Unknown

Unknown
  ├── Biller later confirms ───────────────────────> Completed
  └── Biller later refuses / reconciliation finds
      no payment ──────────────────────────────────> Failed

Failed
  └── Held funds released to wallet ───────────────> Refunded
```

`Completed`, `Rejected`, and `Refunded` are final states. A payment in
`Unknown` must not be refunded automatically; funds are returned only
when the system is certain that the biller did not receive the payment.

## Key Business Rules

The following values are defined by the project brief and must be
configurable rather than hardcoded in business logic.

  -----------------------------------------------------------------------
  Rule                                Value
  ----------------------------------- -----------------------------------
  Daily payment limit --- basic       5,000 EGP
  account                             

  Daily payment limit --- verified    30,000 EGP
  account                             

  Single payment amount               Minimum 5 EGP; maximum 10,000 EGP

  Electricity and water fee           Fixed 2.50 EGP

  Mobile top-up fee                   1.5% of the amount, minimum 1 EGP

  Internet fee                        2 EGP up to 200 EGP; 4 EGP above
                                      200 EGP

  Promotion                           Zero fee for one selected biller
                                      during configured start and end
                                      dates

  Agent commission                    40% of the service fee, credited to
                                      the agent's wallet when payment
                                      completes

  Velocity rule                       More than 5 payments in 60 seconds
                                      from one account blocks the account
                                      for 10 minutes

  Live biller timeout                 10 seconds; payment becomes
                                      `Unknown` after timeout

  Unknown payment retries             Up to 3 re-queries, after 1, 5, and
                                      15 minutes, then wait for
                                      reconciliation

  Notification retries                Retry a failed SMS or email 3
                                      times, then mark it undelivered

  Money representation                Exact decimal types; never use
                                      floating-point types
  -----------------------------------------------------------------------

### Financial Integrity

-   Wallets distinguish between available and held funds.
-   Every balance change creates a ledger entry.
-   Wallet balances are derived from ledger entries; balances must not
    be overwritten directly.
-   Funds are held before a biller is called.
-   A failed payment releases its held funds.
-   An `Unknown` payment retains its hold until its outcome is known.
-   Repeated payment requests with the same idempotency key return the
    original result.

## Architecture and Design

For Phase 1, the project brief requires a layered or hexagonal
modular-monolith architecture. Architecture decisions will be documented
and refined as the project progresses.

The design pack is maintained under `docs/design/` and contains editable
PlantUML or Mermaid source files:

-   Use-case diagram
-   Domain class diagram
-   Pay-a-bill sequence diagram
-   Refund-a-failed-payment sequence diagram
-   Payment state diagram
-   Database ER diagram

The diagrams are reviewed and corrected by the team. Source files,
rather than screenshots, are the required deliverables.

## Repository Structure

The repository will evolve as implementation and DevOps work are
completed. The intended structure is:

``` text
PayLink/
├── .github/
│   └── workflows/
│       └── ci.yml
├── docs/
│   ├── design/
│   ├── requirements.md
│   └── prompt-log.md
├── src/
├── Dockerfile
├── compose.yaml
└── README.md
```

The exact Spring Boot source layout and additional files will be added
when the application skeleton is created. This is the intended
organization; it does not imply that every listed file already exists.

## Getting Started

The repository and DevOps foundation are being set up. The Dockerfile,
Docker Compose configuration, and CI workflow will be added and verified
during Phase 1.

Run the full test suite and JaCoCo coverage check locally:

```bash
./mvnw clean verify
```

Start the full stack (application, SQL Server, RabbitMQ, and mock billers):

```bash
docker compose up -d --build
docker compose ps
```

For deployment, health checks, and rollback details, see `docs/deployment.md`. For design patterns and TDD evidence, see `docs/design-patterns-and-tdd.md`.

The Phase 1 target is that a teammate can clone the repository and run:

``` bash
docker compose up
```

The application and database should start successfully, with the mock
billers included in the Compose environment as required by the project
brief.

## Development Workflow

-   `main` is the protected integration branch.
-   Changes are developed on separate branches.
-   Changes are submitted through pull requests.
-   Another teammate reviews each pull request before it is merged.
-   GitHub Actions will build, lint, and run at least one test on every
    push.
-   AI-generated changes are reviewed and tested before being trusted.
-   The team records AI prompts and evaluates generated results in
    `docs/prompt-log.md`.

Do not commit passwords, real personal data, or other secrets to the
repository.

## Project Phases

### Phase 1 --- Requirements, Design, and DevOps Foundation

Phase 1 includes:

-   Requirements pack (`docs/requirements.md` and PDF).
-   Six editable design diagrams under `docs/design/`.
-   GitHub repository with a protected `main` branch and pull-request
    rules.
-   Dockerfile and Docker Compose configuration that start an empty
    application and database.
-   GitHub Actions workflow that builds, lints, and runs at least one
    test on every push.
-   Prompt log (`docs/prompt-log.md`).

### Phase 2 --- Complete System

Phase 2 extends the foundation into the working PayLink backend,
including:

-   Core modules integrated with at least three mock billers.
-   REST API documented with OpenAPI.
-   Unit and integration tests, including automated tests for the eight
    hard cases in the brief.
-   At least five design patterns applied for justified reasons.
-   Architecture decision records and architecture evolution.
-   ElectroCo API v2 change request.
-   Expanded CI/CD, local deployment, health check, and rollback
    documentation.
-   Final report and demonstration.

## Source of Truth

The **PayLink Year Work Project - Student Brief** is the authoritative
source for project scope, business rules, technical requirements, and
deliverables.

This README is an overview for contributors. Where details are not yet
finalized, they are identified as pending rather than presented as
completed decisions.
