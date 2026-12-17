# Design

## Context

- Requirements: `specs/operator-audit/spec.md`.
- Legacy sources: `auth/AuthFilter`, `EntraIdTokenReader`, `EntraUser`, `AuthConfig`; `service/AuditService`, `CallerResolver`; `repository/models/AuditRecordEntity`.

## Decisions

### D1 – Servlet filter, no Spring Security
- A `OncePerRequestFilter` on `/api/**` parses the JWT with Nimbus (`JWTParser.parse`, claims only) and stores the `Operator` in a request attribute. It is exposed to controllers through a `@CurrentOperator` argument resolver.
- **Rationale:** validation happens in APIM (DR). Spring Security would add configuration with no benefit.

### D2 – Audit in the caller's flow
- `AuditService.record(operator, action, attemptId)` runs in its own `REQUIRES_NEW` transaction, before the response body is returned. Any failure is mapped to `AUDIT_UNAVAILABLE`.
- Check DB and RE events record after the attempt is resolved and before the data is returned, so a 404 is not audited for those two actions. Token lookup records both hits and misses.

### D3 – Schema (`0006-operator-audit.sql`)
`audit_record(id, actor_id varchar(64), action varchar(32), attempt_id varchar(64), recorded_at)`, with an index on `recorded_at`. The table is not part of the retention job.

## Open Questions

- Audit retention period: the DR does not define one. Entries are kept indefinitely until a period is decided; adding one later is a retention-job change that does not affect this spec's other requirements.

