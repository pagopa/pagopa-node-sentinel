# Spec Delta

## Purpose

Identifies the operator behind each console request and keeps a persistent audit trail of the explicit actions that can expose sensitive data.

## ADDED Requirements

### Requirement: Operator identity
For every `/api` request except CORS preflight, the service SHALL decode the `Authorization: Bearer` Entra ID token (validated upstream by APIM) and take the operator id from claim `oid`, the email from `email`, `preferred_username` or `upn`, and the name from `name`. A missing or undecodable token, or one without `oid`, SHALL get 401 `UNAUTHORIZED`. Health, info and OpenAPI endpoints SHALL NOT require a token.

#### Scenario: Valid token
- **WHEN** a request carries a token with `oid` `abc`
- **THEN** the request proceeds with operator id `abc`

#### Scenario: Missing token
- **WHEN** a `/api` request has no `Authorization` header
- **THEN** the response is 401 `UNAUTHORIZED`

#### Scenario: Health without token
- **WHEN** `/actuator/health` is called without a token
- **THEN** it answers normally

### Requirement: Authentication switch
Authentication SHALL be enabled by default. When disabled by configuration (local runs, tests), requests SHALL proceed with operator id `local`.

#### Scenario: Local run
- **WHEN** authentication is disabled and a request has no token
- **THEN** the request proceeds as operator `local`

### Requirement: Audited actions
The service SHALL record an audit entry (operator id, action, attempt id when known, time in UTC) for every execution of `TOKEN_LOOKUP` (hit or miss), `CHECK_DB` and `RE_EVENTS`. It SHALL NOT record the searched token or any payload.

#### Scenario: Token lookup miss
- **WHEN** an operator looks up a token that does not exist
- **THEN** an audit entry `TOKEN_LOOKUP` without attempt id is recorded and the response is 404

#### Scenario: RE consultation
- **WHEN** an operator reads the RE events of an attempt
- **THEN** an audit entry `RE_EVENTS` with that attempt id is recorded

### Requirement: Audit is mandatory
When the audit entry cannot be persisted, the action SHALL be refused with 500 `AUDIT_UNAVAILABLE` and SHALL NOT return data.

#### Scenario: Audit store down
- **WHEN** writing the audit entry fails during a Check DB
- **THEN** the response is 500 `AUDIT_UNAVAILABLE` and no state is returned

### Requirement: Audit persistence
Audit entries SHALL be stored in the observability database and SHALL NOT be removed by the projection retention.

#### Scenario: Old audit entry
- **WHEN** retention runs and an audit entry is 90 days old
- **THEN** the entry is kept

