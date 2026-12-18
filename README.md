# PayLink

**A digital bill-payment and wallet backend system**

PayLink is a Java/Spring Boot backend for paying electricity, water, mobile, and internet bills in Egypt using a digital wallet. Customers can use the platform directly or make payments through authorized agents.

This repository contains the team's Software Engineering Year Work Project at Cairo University: requirements, architecture and design, implementation, automated tests, and a locally runnable CI/CD foundation.

> **Project status:** Phase 2 — implementation, testing, and CI/CD.

## 1. Project overview

PayLink provides a common platform for bill inquiry and payment. It manages wallet funds, fees and commissions, payment limits, duplicate requests, biller integrations, delayed responses, notifications, and reconciliation.

The main engineering priorities are:

- **Financial correctness:** prevent duplicate charges and negative wallet balances.
- **Reliable payment processing:** handle timeouts, callbacks, retries, and uncertain outcomes safely.
- **Extensibility:** isolate biller-specific protocols behind adapters.
- **Traceability:** retain payment lifecycle history and records of money movements.
- **Maintainability:** keep business responsibilities separated behind module APIs.

## 2. Technology stack

| Area                 | Technology                                                                   |
| -------------------- | ---------------------------------------------------------------------------- |
| Language             | Java 21                                                                      |
| Backend              | Spring Boot, Maven                                                           |
| Database             | Microsoft SQL Server; H2 for selected tests                                  |
| Database migrations  | Flyway                                                                       |
| Messaging            | RabbitMQ / Spring AMQP                                                       |
| Containers           | Docker and Docker Compose                                                    |
| CI                   | GitHub Actions                                                               |
| Testing and coverage | Maven tests and JaCoCo                                                       |
| API description      | OpenAPI (confirm the generated documentation URL in the running application) |

Use the versions pinned in the Maven build and container configuration as the source of truth.

## 3. Architecture

PayLink is implemented as a **modular monolith**, not as a collection of independently deployed microservices. The application is one Spring Boot application with modules that own their business logic and data-access responsibilities. Modules communicate through public Java APIs for synchronous operations. RabbitMQ is used for asynchronous notification and reconciliation workflows.

The principal modules are:

| Module               | Responsibility                                                                                                                    |
| -------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| Accounts and Wallet  | Customer and agent accounts, verification levels, wallet balances, ledger entries, holds, top-ups, and supported refunds/releases |
| Biller Catalog       | Biller and service definitions, required input fields, amount limits, and activation status                                       |
| Payment Processing   | Payment orchestration, lifecycle transitions, idempotency, and payment history                                                    |
| Biller Integration   | Biller adapters, protocol differences, timeouts, and callback handling                                                            |
| Fees and Commissions | Fee calculation, promotions, and agent commissions                                                                                |
| Fraud Checks         | Payment limits, velocity checks, and account blocking decisions                                                                   |
| Notifications        | SMS, email, and push delivery with retry handling                                                                                 |
| Reconciliation       | Settlement-file processing and discrepancy reporting                                                                              |

Modules must use another module's public API rather than directly accessing its repositories. Notifications and Reconciliation consume asynchronous events; they do not independently decide or overwrite payment outcomes.

## 4. Biller integrations

The required mock billers are:

| Biller    | Service       | Integration behavior                                                                              |
| --------- | ------------- | ------------------------------------------------------------------------------------------------- |
| ElectroCo | Electricity   | REST/JSON; inquiry and immediate payment response; API v2 change request is documented separately |
| AquaCo    | Water         | SOAP-style XML over HTTP; slower responses and biller-specific validation/error behavior          |
| TopUpNet  | Mobile top-up | REST/JSON with an initial acceptance response and a later success/failure callback                |
| NetCo     | Internet      | Optional daily batch CSV integration, if enabled in the current deployment configuration          |

A biller timeout is an uncertain result, not proof of failure. The payment must remain `Unknown` with its funds held until reliable evidence establishes the outcome. The adapter must not blindly resubmit an uncertain payment.

## 5. Payment lifecycle and financial rules

The implemented lifecycle follows the project brief:

```text
Initiated -> FundsHeld -> SentToBiller -> Completed
     |                         |               v                         +-> Failed  +-> Unknown
  Rejected                                  |       |
                                            +-> Completed / Failed
Failed -> Refunded (release of held funds)
```

`Completed`, `Rejected`, and `Refunded` are final states under the stated lifecycle. A payment in `Unknown` must not be refunded automatically. The separate requirement concerning refunds of already-completed payments remains an unresolved requirements conflict; do not infer that `Completed -> Refunded` is supported.

Key rules include:

- Wallets distinguish available funds from held funds.
- Every money movement must be represented in the financial records.
- Funds are reserved before the biller is called.
- The biller HTTP call is made outside the database transaction that reserves funds.
- Failed payments release their hold; uncertain payments retain it.
- Repeated payment requests with the same idempotency key return the original result; reusing the key for a different request is not accepted.
- Financial values use exact decimal types, not floating-point types.

The brief's numerical limits, fee rules, retry policies, and unresolved interpretations are documented in `docs/requirements.md` and the related policy/ADR documents. Consult those documents rather than treating this overview as the detailed specification.

## 6. Repository layout

The repository includes the following key areas (the exact source package layout is visible in `src/`):

```text
PayLink/
├── .github/workflows/       # GitHub Actions workflows
├── docs/
│   ├── adr/                 # Architecture Decision Records
│   ├── design/              # Editable PlantUML/Mermaid diagrams
│   ├── prompt-log.md        # AI prompt and review log
│   ├── requirements.md     # Requirements and ambiguity register
│   ├── design-patterns-and-tdd.md
│   ├── architecture-quality-analysis.md
│   └── deployment-comparison.md
├── src/
├── Dockerfile
├── compose.yaml             # or compose.yml, as present in the repository
├── .env.example
├── mvnw
└── pom.xml
```

Some optional files may be absent or named differently in a particular branch. The checked-out repository is authoritative.

## 7. Prerequisites

For the containerized setup:

- Git
- Docker Desktop (Windows/macOS) or Docker Engine with the Docker Compose plugin (Linux)
- Docker Compose v2
- Enough memory and disk space for the application, SQL Server, RabbitMQ, and mock billers

For running Maven commands directly on the host:

- JDK 21
- The repository's Maven Wrapper (`mvnw` / `mvnw.cmd`)

On Windows, run the equivalent commands in PowerShell and use `mvnw.cmd` where appropriate.

## 8. Getting started — two commands

Clone the repository, then start the full Compose stack:

```bash
git clone https://github.com/yassin-mahdy/PayLink.git
cd PayLink
```

```bash
docker compose up -d --build
```

The first command block clones the project and enters its directory; the second builds and starts the services defined by the Compose file. If the repository requires local environment values, copy `.env.example` to `.env` and fill in the documented local values before starting Compose. Never put real credentials in Git.

Useful follow-up commands (not part of the two-command startup):

```bash
docker compose ps
docker compose logs -f
```

Stop the stack with:

```bash
docker compose down
```

To remove the Compose volumes as well (this deletes local database data), use `docker compose down -v` only when you intentionally want a clean local environment.

## 9. Tests and coverage

Run the full Maven verification, including tests and the configured JaCoCo coverage check:

```bash
./mvnw clean verify
```

On Windows PowerShell:

```powershell
.\mvnw.cmd clean verify
```

The Phase 2 verification result recorded during development was **328 tests, 0 failures, 0 errors, and 0 skipped**, with `git diff --check` clean at that checkpoint. This is a historical development result, not a guarantee that the current checkout will produce the same result; rerun the command on the submitted commit and report the resulting coverage value from the build.

## 10. API documentation and service checks

The API is intended to be documented through OpenAPI. Once the application is running, check the Spring configuration and application logs for the configured Swagger UI / OpenAPI locations. Do not assume a URL if the OpenAPI dependency or route is not present in the checked-out build.

Check service health and logs with:

```bash
docker compose ps
docker compose logs -f <service-name>
```

Replace `<service-name>` with a service listed by `docker compose ps`.

## 11. Development workflow

- Work on a feature branch rather than directly on `main`.
- Submit changes through a pull request.
- Request a teammate review before merging.
- Run `./mvnw clean verify` before submitting a change.
- Keep module ownership boundaries: do not access another module's repositories directly.
- Add or update automated tests with behavior changes.
- Review AI-generated code and verify it against requirements, tests, and architecture decisions.
- Record significant AI prompts, corrections, and rejected suggestions in `docs/prompt-log.md`.
- Never commit passwords, production credentials, personal data, or other secrets.

## 12. Documentation

| Document                                | Contents                                                           |
| --------------------------------------- | ------------------------------------------------------------------ |
| `docs/requirements.md`                  | Functional/non-functional requirements, ambiguities, and decisions |
| `docs/adr/`                             | Architecture decisions and trade-offs                              |
| `docs/design/`                          | Editable architecture and UML diagrams                             |
| `docs/design-patterns-and-tdd.md`       | Pattern rationale, implementation references, and TDD evidence     |
| `docs/architecture-quality-analysis.md` | Performance, availability, and modifiability analysis              |
| `docs/deployment-comparison.md`         | Local and cloud deployment comparison                              |
| `docs/prompt-log.md`                    | AI prompts, outputs, review findings, and corrections              |
| `docs/Phase2_Final_Report.md`           | Phase 2 final report                                               |

## 13. Project source of truth

The official **PayLink Year Work Project — Student Brief** is the authority for project scope and required deliverables. The approved Requirements Pack and Architecture & Interface Agreement record the team's interpretations and decisions. Where they identify an unresolved ambiguity, keep it unresolved until the team or instructor clarifies it; do not silently turn an assumption into a business rule.
