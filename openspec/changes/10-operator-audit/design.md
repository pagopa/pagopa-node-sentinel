# Design

## Context

- Requirements: `specs/operator-audit/spec.md`. Authentication and roles: `api-access` (`01-platform-hardening`).
- Legacy sources: `auth/AuthFilter`, `EntraIdTokenReader`, `EntraUser`, `AuthConfig`; `service/AuditService`, `CallerResolver`; `repository/models/AuditRecordEntity`.
- "All operations" of the DR are covered by APIM diagnostic logs carrying the caller `oid` (`01-platform-hardening` D2); this change covers the sensitive actions.

## Decisions

### D1 – Identity from the validated token

- An `Operator` record (`id`, `email`, `name`) is built from the Spring Security `Jwt` of the current request: `oid`, then `email` / `preferred_username` / `upn`, then `name`. A controller receives it through a small `@CurrentOperator` argument resolver.
- A validated token without `oid` is rejected with 401 by the resolver (it cannot be audited).
- **Replaces:** the legacy decode-only filter (Nimbus `JWTParser`, no signature check) and the `AUTH_ENABLED` switch. Tests build tokens with `spring-security-test`; local runs use a dev token.

### D2 – Audit in the caller's flow

- `AuditService.record(operator, action, attemptId, outcome)` runs in its own `REQUIRES_NEW` transaction, before the response body is returned; `correlation_id` is taken from MDC. Any failure is mapped to `AUDIT_UNAVAILABLE`.
- Check DB and RE events record after the attempt is resolved and before the data is returned, so a 404 is not audited for those two actions. Token lookup records both hits (`FOUND`) and misses (`NOT_FOUND`).
- **Alternative considered:** an `@Audited` annotation with an aspect (cross-cutting rule of `AGENTS.md`). Rejected for now: the entry depends on the result (hit/miss, resolved attempt id) and its failure must block the response; an explicit call keeps that control flow visible. To revisit if more actions are added (resubmission, cache purge).

### D3 – Schema (`0006-operator-audit.sql`)

- `audit_record(id, actor_id varchar(64), action varchar(32), attempt_id varchar(64), outcome varchar(16), correlation_id varchar(64), recorded_at)`, `SEQUENCE` id, index on `recorded_at`.
- A `BEFORE UPDATE OR DELETE` trigger raises an exception: entries are append-only even for the owner role used by the service. The table is not part of the retention job.

## Open Questions

- Audit retention period: the DR does not define one. Entries are kept indefinitely; a retention job, when decided, will disable the trigger only inside its own migration-managed function.
