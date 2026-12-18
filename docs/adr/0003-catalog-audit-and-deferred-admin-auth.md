# ADR 0003: Catalog Audit Logging and Deferred Admin Authorization

- **Status:** Accepted with deferred security work (pending A confirmation on auth)
- **Scope:** Biller Catalog (`US-06`, `US-07`)

## Context

`US-06` requires admin operations to add, edit, and disable billers (`AC1`-`AC3`), restrict those operations to admins (`AC4`), and write every admin action to the audit log (`AC5`). `US-07` requires reading active billers and full service details (`AC1`-`AC2`). Currently, `pom.xml` has no `spring-security` dependency and admin identity definition remains open (`AMB-08`).

## Decision

1. Implement `GET /api/v1/billers/{code}` for service details and `PUT /api/v1/billers/{code}` for updating limits and required fields.
2. Record `BILLER_CREATED`, `BILLER_UPDATED`, and `BILLER_DISABLED` through `AuditLogWriter` with `targetType = "BILLER"` and `paymentId = null`.
3. Defer admin role enforcement (`US-06 AC4`) until authentication/authorization is introduced across the application and `AMB-08` is resolved.

## Consequences

- Catalog updates, details retrieval, and audit traceability are complete without introducing uncoordinated security configuration into shared `pom.xml`.
- Before production deployment, admin endpoints must be protected by role-based authorization.

## Security Limitation and Follow-up

Admin authorization is not implemented as part of this decision. Consequently, the catalog administration endpoints must not be considered production-ready or exposed to untrusted users until authentication and role-based authorization are implemented.

This is a known outstanding security requirement, not a completed acceptance criterion. The implementation must be revisited when the authentication and authorization requirements are finalized.
