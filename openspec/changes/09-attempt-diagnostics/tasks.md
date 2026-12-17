# Tasks

## 1. Check DB

- [ ] 1.1 Add the optional read-only Online datasources and `OnlineRouter` (design D1), with a test showing that a disabled datasource is not created; verify `mvn verify`
- [ ] 1.2 Implement `GET /api/attempts/{id}/check-db`, with Testcontainers tests (match, absent snapshot, 404, 422 missing/unconfigured, 503 timeout, write rejected); verify they pass

## 2. RE consultation

- [ ] 2.1 Add the Kusto client, the KQL template and the time conversion (design D2), with unit tests for query building and time conversion; verify they pass
- [ ] 2.2 Implement the signed cursor, the 24 h / retention / 1000-row limits and the concurrency and rate limiter, with unit tests; verify they pass
- [ ] 2.3 Implement `POST /api/attempts/{id}/re-events` (scopes, decoding, omission reasons, error mapping 400/404/410/429/502/503/504), with a fake `ReSource`; verify the web tests pass
- [ ] 2.4 Add gating, log silencing and redaction (design D3), with a test proving that the disabled endpoint never calls the source; verify it passes

## 3. Deployment and docs

- [ ] 3.1 Add the Online env/Key Vault secrets and the Data Explorer endpoint to helm (RE disabled in every environment), request the identity viewer role on ADX; verify `helm template`
- [ ] 3.2 Verify with web tests that both endpoints return 403 to a `Reader` and succeed for an `Operator`
- [ ] 3.3 Write the RE pre-activation checklist in `README.md`

