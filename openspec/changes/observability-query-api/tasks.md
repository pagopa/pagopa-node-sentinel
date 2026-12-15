# Tasks

## 1. Common API layer

- [ ] 1.1 Implement `QueryParams` (strict validation, window, filters, aggregate policy), the error advice (`{code,message}`) and the `no-store` filter, with unit and web tests; verify they pass
- [ ] 1.2 Implement the stateless keyset cursor (design D3) with tests for round trip, tampering and query mismatch; verify they pass

## 2. Catalog, freshness, lists, detail

- [ ] 2.1 Implement `GET /api/catalog` and `GET /api/freshness` with web tests; verify they pass
- [ ] 2.2 Implement `GET /api/payments` and `GET /api/attempts` (filters, `~unknown`, optional window, pagination) with Testcontainers web tests; verify they pass
- [ ] 2.3 Implement `GET /api/payments/{pa}/{nav}` (timelines in `id` order, `paymentToken`, flags, 404) with tests; verify they pass
- [ ] 2.4 Implement `POST /api/token-lookup` with tests (found, 404, 400, query rejected); verify they pass

## 3. Aggregates

- [ ] 3.1 Implement the SQL overview sections (design D2) and `GET /api/overview`, including primitive counters, with characterization tests on a fixture projection; verify they pass
- [ ] 3.2 Implement the creditor endpoints (`/creditors`, `/creditors/{pa}`, `/creditors/{pa}/stations`) with tests for sorting and pagination; verify they pass
- [ ] 3.3 Implement `GET /api/analytics/activations-outcomes` (design D5) with a characterization test; verify it passes

## 4. Contract and performance

- [ ] 4.1 Regenerate `openapi/openapi.json` and record the diff against the legacy `observability_openapi.json`, which must contain only the intentional changes (design D1)
- [ ] 4.2 Add a k6 scenario in `performance-test/` for the overview over 1 h, 1 d and 60 d windows; verify it runs locally
- [ ] 4.3 Document the API in `README.md` (endpoints, filters, errors)

