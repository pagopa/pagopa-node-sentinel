# Tasks

## 1. Schema

- [ ] 1.1 Add changeset `0003-primitive-monitoring.sql` and its entities (design D1); verify the migration test passes

## 2. Counting

- [ ] 2.1 Port `PrimitiveAdmission` and `PrimitiveDirection` with unit tests (admission rules, direction cases); verify they pass
- [ ] 2.2 Implement the `PrimitiveEventHandler` (call pairing, per-batch counter aggregation and ordered upserts, `MISSING_EVENT_TIME`) with tests for request/response in both orders, duplicates and a slow response; verify they pass

## 3. Sweeper

- [ ] 3.1 Implement the `SKIP LOCKED` sweeper and the stale-row cleanup (design D3) with tests for an unanswered call, a response after the warning, and a late-ingested request; verify they pass

## 4. Warning list

- [ ] 4.1 Implement `GET /api/overview/primitive-warnings` (validation, window, filters, keyset cursor) with web tests, including list/counter agreement; verify they pass and the OpenAPI document lists the endpoint

## 5. Retention

- [ ] 5.1 Extend the retention job (design D5) with tests; verify they pass

