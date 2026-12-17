# Tasks

## 1. Common API layer

- [ ] 1.1 Implement `QueryParams` (strict validation, 24-hour window, filters, `sections`, aggregate policy, window-or-exact-key rule for lists), the query error codes on the `01` advice and the `no-store` filter, with unit and web tests (including 403 without `Reader`); verify they pass
- [ ] 1.2 Implement the stateless keyset cursor (design D4) with tests for round trip, tampering and query mismatch; verify they pass

## 2. Lists, detail, service identifiers

- [ ] 2.1 Implement `GET /api/serviceIdentifiers` from configuration with a web test; verify it passes
- [ ] 2.2 Implement `GET /api/payments` and `GET /api/attempts` (filters, `~unknown`, window semantics, exact-key search, pagination) with Testcontainers web tests; verify they pass
- [ ] 2.3 Implement `GET /api/payments/{pa}/{nav}` (timelines in `id` order, `paymentToken`, flags, 404) with tests; verify they pass
- [ ] 2.4 Implement `POST /api/token-lookup` with tests (found, 404, 400, query rejected); verify they pass

## 3. Aggregates

- [ ] 3.1 Implement the shared "active in window" predicate and the SQL overview sections (design D2), including primitive counters, freshness and nearest-rank durations, with characterization tests on a fixture projection; verify they pass
- [ ] 3.2 Add the 5-second single-flight snapshot cache (design D3) with tests showing one database computation for two identical sequential and two identical concurrent requests; verify they pass
- [ ] 3.2.1 Add the concurrency limit and query timeout on aggregate sections (design D3.1) with tests: excess concurrent requests wait or are rejected as configured, a slow query returns 503 `QUERY_TIMEOUT`; verify they pass
- [ ] 3.3 Implement the creditor endpoints (`/creditors`, `/creditors/{pa}`, `/creditors/{pa}/stations`) with tests for sorting and pagination; verify they pass
- [ ] 3.4 Implement `GET /api/analytics/activations-outcomes` (design D6) with a characterization test; verify it passes

## 4. Contract and performance

- [ ] 4.1 Regenerate `openapi/openapi.json` and list the differences from the legacy `observability_openapi.json` (design D1) in the PR
- [ ] 4.2 Add a k6 scenario in `performance-test/` for the overview over 5 min, 1 h and 24 h windows at the target volumes; verify p95 < 1 s (1 h) and < 5 s (24 h), otherwise apply the D2 fallback
- [ ] 4.3 Document the API in `README.md` (endpoints, filters, window rules, errors)

