# Proposal

## Why

The DR requires a persistent audit of operators and of the operations they perform through the console. Every request is already traced at the gateway (APIM diagnostic logs with the caller object id, `01-platform-hardening`); the explicit actions that can expose sensitive data (token lookup, Check DB, RE consultation) need a durable, tamper-resistant record in the service database. The legacy service only audits token reveal/lookup.

## What Changes

- Take the operator identity (object id, email, name) from the access token validated by Spring Security (`api-access`, `01-platform-hardening`).
- Record an audit entry for `TOKEN_LOOKUP`, `CHECK_DB` and `RE_EVENTS`: operator id, action, attempt id, outcome, correlation id, time.
- Audit entries are append-only: the database rejects updates and deletes.
- If the audit cannot be written, the action is refused with 500 `AUDIT_UNAVAILABLE`.
- **Removed:** `TOKEN_REVEAL` (the endpoint was removed); the legacy decode-only identity filter and the authentication switch (tests use signed test tokens).

## Capabilities

### New Capabilities

- `operator-audit`: operator identity for audit and the audit trail of explicit console actions.

### Modified Capabilities

- None. The audited endpoints keep their behaviour; auditing is added to their flow.

## Impact

- Changeset `0006-operator-audit.sql` (`audit_record`, append-only trigger).
- No new dependency: identity comes from the Spring Security `Jwt` of `01-platform-hardening`.
- Depends on `01-platform-hardening`, `05-observability-query-api` (token lookup) and `09-attempt-diagnostics`.
