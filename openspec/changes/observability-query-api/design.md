# Design

## Context

- Requirements: `specs/observability-query-api/spec.md`.
- Legacy sources: `resources/ObservabilityResource`, `TokenResource`; `service/ObservabilityService`, `AggregationService`, `QuerySupport`, `CursorService`, `ProjectionMapper`; `domain/ProjectionLogic`, `Filters`; DTOs in `dto/`; legacy contract in `openapi/observability_openapi.json`.
- The legacy service aggregates in memory (`repository.loadActiveIn(...)` followed by `AggregationService`). This is the main performance issue fixed here.

## Goals / Non-Goals

**Goals:** legacy response shapes (frontend compatibility), database-side aggregation, stateless pagination.

**Non-Goals:** SSE (`live-updates`), audit of token lookup (`operator-audit`), primitive warning list (`primitive-monitoring`).

## Decisions

### D1 – Contract compatibility
- DTO field names and nesting are kept from the legacy `observability_openapi.json`. The OpenAPI document of this service is regenerated and compared with the legacy one; the differences are listed in the PR.
- Intentional differences:
  - `AttemptDto.tokenDisplay` is replaced by `paymentToken`;
  - the endpoints `reveal`, `serviceIdentifiers` and `/internal/**` are removed;
  - `410 CURSOR_EXPIRED` disappears from list endpoints.
- **Alternative rejected:** redesigning the API now. The frontend is out of scope, and the DR does not ask for it.

### D2 – Database-side aggregation
Each overview section is one SQL query over the projection tables, filtered by window and filters:
- state counts: `GROUP BY current_state`;
- matrices: `GROUP BY psp|canale, current_state`;
- traffic: `date_bin(bucket, attempt_started_at, origin)`;
- transition trends: a `UNION ALL` of the three transition tables, grouped by bucket, entity, state and basis;
- durations: `LAG()` over transitions per entity, then `avg`, `percentile_cont(0.5)` and `percentile_cont(0.95)`;
- anomalies: `EXISTS` on basis `ANOMALY`.

All queries run in one read-only transaction, so the snapshot is consistent. The "active in window" rule is a shared SQL predicate, an `EXISTS` on dated transitions or `attempt_started_at` in the window. A missing index found in the query plan is added in changeset `0004-query-indexes.sql`.
- **Alternative rejected:** materialized aggregate tables kept up to date by ingestion. They are faster to read, but they duplicate the windowing logic and make retention harder. It is to be revisited if the performance test fails at the DR volumes.

### D3 – Stateless keyset cursors
- The cursor is the Base64 of the last sort key plus a hash of the normalized query.
- A cursor reused with a different query, or that fails to decode, returns 400.
- The legacy in-memory cursor store with a 5-minute TTL is removed, and so is the frozen-snapshot pagination used for short lists.

### D4 – Strict validation
- A single `QueryParams` component is ported from `QuerySupport`. Each endpoint declares its allowed parameter names.
- Errors go through a `@RestControllerAdvice` that produces `{code, message}`. Codes: `INVALID_REQUEST`, `UNSUPPORTED_AGGREGATION`, `NOT_FOUND`, `INTERNAL_ERROR`.

### D5 – Analytics
- Activations come from attempt transitions `PAYING` whose trigger is `activatePaymentNotice` or `activatePaymentNoticeV2`.
- Outcomes come from `primitive_count` (`sendPaymentOutcome`, V2).
- The breakdown comes from the current state of the activated attempts and from the trigger of their `CANCELLED` transition (`mod3Cancel`, V2).
- The aggregation is ported from `ObservabilityService.activationsOutcomes` and runs as SQL.

## Risks / Trade-offs

- [SQL aggregation over 60 days may be slow at production volume] → The indexes on `transition_at` and `attempt_started_at` are already in the baseline. The performance test targets the 60-day overview; materialized aggregates remain the fallback (D2).
- [Behavioural drift from the in-memory implementation] → Characterization tests build a fixture projection and compare the new overview, list and analytics responses with expected JSON computed by the legacy logic (`mocks/model.mjs` rules).

