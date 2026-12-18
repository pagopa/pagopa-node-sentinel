# Tasks

## 1. Identity

- [ ] 1.1 Implement the `Operator` record and the `@CurrentOperator` resolver on the Spring Security `Jwt` (design D1), with web tests (valid token, token without `oid`); verify they pass

## 2. Audit

- [ ] 2.1 Add changeset `0006-operator-audit.sql` (table, sequence, append-only trigger) and the entity; verify the migration test passes and a test proves `UPDATE`/`DELETE` are rejected
- [ ] 2.2 Implement `AuditService` and wire it into token lookup, Check DB and RE events (design D2), with tests for each action, outcome, correlation id and `AUDIT_UNAVAILABLE`; verify they pass
- [ ] 2.3 Verify the retention job does not touch `audit_record` (test)

## 3. Docs

- [ ] 3.1 Document identity, audited actions and the APIM logs covering all requests in `README.md`
