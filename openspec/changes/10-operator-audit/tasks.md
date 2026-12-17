# Tasks

## 1. Identity

- [ ] 1.1 Implement the identity filter, the auth switch and the `@CurrentOperator` resolver (design D1), with web tests (valid, missing, malformed, no `oid`, preflight, health, auth disabled); verify they pass

## 2. Audit

- [ ] 2.1 Add changeset `0006-operator-audit.sql` and the entity; verify the migration test passes
- [ ] 2.2 Implement `AuditService` and wire it into token lookup, Check DB and RE events (design D2), with tests for each action and for `AUDIT_UNAVAILABLE`; verify they pass
- [ ] 2.3 Verify the retention job does not touch `audit_record` (test)

## 3. Deployment

- [ ] 3.1 Add `AUTH_ENABLED=true` to `helm/values-{dev,uat,prod}.yaml` and document identity and audit in `README.md`; verify `helm template`

