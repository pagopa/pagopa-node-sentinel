# Design

## Context

- Requirements: `specs/observability-query-api/spec.md`.
- Console usage (frontend analysis): overview (all sections, including primitives and the recipient-station matrix), payment and attempt lists, payment detail, token lookup, creditor and station views, primitive warnings, analytics, `/api/serviceIdentifiers`. Not used: `/api/catalog` (only service identifiers are read, states are hard-coded), `/api/freshness`, `/api/me`, `reveal`.
- Legacy sources: `resources/ObservabilityResource`, `TokenResource`; `service/ObservabilityService`, `AggregationService`, `QuerySupport`, `CursorService`, `ProjectionMapper`; `domain/ProjectionLogic`, `Filters`; DTOs in `dto/`.
- The legacy service aggregates in memory (`repository.loadActiveIn(...)` + `AggregationService`). Scope is now real-time only: windows up to 24 hours, no pre-aggregated data, history from other sources (ADX, NDP DB).

## Goals / Non-Goals

**Goals:** legacy window semantics (`ProjectionLogic.withinWindow`), database-side aggregation on the raw projection, stateless pagination, only the API the console uses.

**Non-Goals:** SSE (`live-updates`), audit of token lookup (`operator-audit`), primitive warning list (`primitive-monitoring`), history views, stuck attempts (`stuck-attempts`).

## Decisions

### D1 – Contract: keep what is used, drop the rest
- Response shapes stay those of the legacy contract where the console reads them.
- Changes:
  - `Attempt.tokenDisplay` becomes `paymentToken` (clear token); `reveal` is removed;
  - `/api/catalog`, `/api/freshness`, `/api/me` and `/internal/**` are removed; freshness is embedded in snapshots and deltas, without the unused `gapsDetected` and `lastPublishedAt`;
  - `/api/serviceIdentifiers` reads the Nodo instances from configuration (`sentinel.service-identifiers`, the same allowlist as the check-DB datasources);
  - `410 CURSOR_EXPIRED` disappears from list endpoints.
- The frontend is not frozen: it is re-engineered after the backend with the same approach.

### D2 – Database-side aggregation on the raw projection
- "Active in window" is one shared SQL predicate: `attempt_started_at` in the window, or `EXISTS` a non-`ANOMALY` transition with `transition_at` in the window. The `(transition_at, owner id)` indexes make it an index-only lookup, and `recorded_at >= :from - :skew` prunes transition partitions to 1–2 days.
- Each overview section is one native `@Query` (Spring Data, returning records or projections) over the active entities, in one read-only transaction; `sections` selects which ones run:
  - state counts: `GROUP BY current_state`; matrices: `GROUP BY psp|canale|stazione_recipient, current_state`;
  - traffic: `date_bin(bucket, attempt_started_at, from)`;
  - transition trends: `UNION ALL` of the three transition tables, grouped by bucket, entity, state and basis;
  - durations: `LAG()` over transitions per entity, then `avg` and `percentile_disc(0.5 / 0.95)` (nearest-rank, as the console contract);
  - anomalies: `EXISTS` on basis `ANOMALY`.
- **Fallback (only if the performance test fails on 24 h):** activity-overlap predicate on new `first_activity_at` / `last_activity_at` columns: an attempt is active if `first_activity_at < to AND last_activity_at >= from`. It differs from legacy only for attempts with a gap without events longer than the window.

### D3 – Snapshot cache
- Aggregate responses are cached per normalized query (window rounded to the second for `live` windows) for 5 s, per instance (Caffeine), with `@Cacheable(sync = true)`: concurrent identical requests on one instance trigger one computation (single flight). With 3–8 operators this bounds the database load; live deltas keep the screen updated in between.
- `sections` is part of the cache key; a view asks only for the sections it renders (e.g. Analytics needs trends and durations, not matrices).

### D3.1 – Protecting ingestion without a read replica
- No read replica and a single deployment: dashboard queries share the Hikari pool with ingestion. Each aggregate section method is annotated `@ConcurrencyLimit` (`sentinel.query.max-concurrent`, default 4), below the pool size, so ingestion always finds free connections.
- Aggregate repository methods carry the query-timeout hint (`jakarta.persistence.query.timeout`, `sentinel.query.timeout`, default 10 s): PostgreSQL cancels the statement and the advice maps it to 503 `QUERY_TIMEOUT`.
- **Alternative rejected:** a second Hikari pool for queries. With Spring Data JPA it needs a second persistence unit or a routing datasource; the concurrency limit gives the same protection with no extra wiring.

### D4 – Stateless keyset cursors
- The cursor is the Base64 of the last sort key plus a hash of the normalized query; a mismatching or undecodable cursor returns 400. It works across instances.

### D5 – Strict validation
- A single `QueryParams` component is ported from `QuerySupport`; each endpoint declares its allowed parameter names.
- Errors use the RFC 9457 advice of `01-platform-hardening` (`ProblemDetail` with `code`): `400 INVALID_REQUEST`, `400 UNSUPPORTED_AGGREGATION` (an unsupported filter combination is a client error on query parameters; `422` fits an unprocessable body, and there is none), `404 NOT_FOUND`, `503 QUERY_TIMEOUT`, `500 INTERNAL_ERROR`.
- Every endpoint is `@PreAuthorize("hasRole('Reader')")`.
- Lists require a window of at most 24 hours, unless both `paFiscalCode` and `noticeNumber` are given: data older than 24 hours is only for drill-down on a single payment.

### D6 – Analytics
- Activations come from attempt transitions `PAYING` triggered by `activatePaymentNotice` or V2; outcomes from `primitive_count` (`sendPaymentOutcome`, V2); the breakdown from the current state of activated attempts and the trigger of their `CANCELLED` transition (`mod3Cancel`, V2). Window at most 24 hours.

## Risks / Trade-offs

- [24-hour window on ~4M attempts / ~20M transitions takes seconds] → Opened once per view and cached 5 s, then updated by deltas; the performance test targets p95 < 1 s for 1 h and < 5 s for 24 h. Overlap predicate as fallback.
- [Behavioural drift from the in-memory implementation] → Characterization tests on a fixture projection compare overview, list and analytics responses with the legacy logic (`mocks/model.mjs` rules).

