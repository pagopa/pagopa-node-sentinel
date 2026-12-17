# Proposal

## Why

The DR requires a persistent audit of operators and of the operations they perform through the console. In this phase only explicit actions are audited (user decision). These are token lookup, Check DB and RE consultation; the last two can expose personal data. The legacy service only audits token reveal/lookup.

## What Changes

- Read the operator identity (object id, email, name) from the Microsoft Entra ID bearer token on every `/api` request. The token is validated by APIM and only decoded here.
- A request without a usable identity gets 401 `UNAUTHORIZED`. Authentication can be disabled for local runs and tests.
- Record an audit entry for `TOKEN_LOOKUP`, `CHECK_DB` and `RE_EVENTS`: operator id, action, attempt id, time.
- If the audit cannot be written, the action is refused with 500 `AUDIT_UNAVAILABLE`.
- **Removed:** `TOKEN_REVEAL` (the endpoint was removed), and the "implicit identity" used when auth is disabled is renamed `local`.

## Capabilities

### New Capabilities
- `operator-audit`: operator identity and audit trail of explicit console actions.

### Modified Capabilities
- None. The audited endpoints keep their behaviour; auditing is cross-cutting.

## Impact

- Changeset `0006-operator-audit.sql` (`audit_record`).
- Dependency for JWT decoding: `com.nimbusds:nimbus-jose-jwt`, already a transitive dependency of Spring Security. It is used directly, without Spring Security.
- Helm: `AUTH_ENABLED` (true in every environment).

