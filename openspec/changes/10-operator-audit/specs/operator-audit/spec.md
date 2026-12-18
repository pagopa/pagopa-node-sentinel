# Spec Delta

## Purpose

Identifies the operator behind each console request and keeps a persistent, append-only audit trail of the explicit actions that can expose sensitive data.

## ADDED Requirements

### Requirement: Operator identity

For every audited action the service SHALL identify the operator from the access token validated as defined in `api-access`: the operator id from claim `oid`, the email from `email`, `preferred_username` or `upn`, and the name from `name`. A validated token without `oid` SHALL get 401 `UNAUTHORIZED`.

#### Scenario: Valid token

- **WHEN** an audited request carries a valid token with `oid` `abc`
- **THEN** the audit entry records operator id `abc`

#### Scenario: Token without oid

- **WHEN** an audited request carries a valid token without `oid`
- **THEN** the response is 401 `UNAUTHORIZED` and no data is returned

### Requirement: Audited actions

The service SHALL record an audit entry (operator id, action, attempt id when known, outcome, correlation id, time in UTC) for every execution of `TOKEN_LOOKUP` (outcome `FOUND` or `NOT_FOUND`), `CHECK_DB` and `RE_EVENTS`. It SHALL NOT record the searched token or any payload.

#### Scenario: Token lookup miss

- **WHEN** an operator looks up a token that does not exist
- **THEN** an audit entry `TOKEN_LOOKUP` with outcome `NOT_FOUND` and without attempt id is recorded and the response is 404

#### Scenario: RE consultation

- **WHEN** an operator reads the RE events of an attempt
- **THEN** an audit entry `RE_EVENTS` with that attempt id and the request correlation id is recorded

### Requirement: Audit is mandatory

When the audit entry cannot be persisted, the action SHALL be refused with 500 `AUDIT_UNAVAILABLE` and SHALL NOT return data.

#### Scenario: Audit store down

- **WHEN** writing the audit entry fails during a Check DB
- **THEN** the response is 500 `AUDIT_UNAVAILABLE` and no state is returned

### Requirement: Audit persistence

Audit entries SHALL be stored in the observability database, SHALL NOT be removed by the projection retention, and SHALL be append-only: any update or delete of an entry SHALL be rejected by the database.

#### Scenario: Old audit entry

- **WHEN** retention runs and an audit entry is 90 days old
- **THEN** the entry is kept

#### Scenario: Tampering attempt

- **WHEN** an `UPDATE` or `DELETE` is executed on an audit entry
- **THEN** the database rejects the statement and the entry is unchanged
