# Proposal

## Why

Operators need the console read API for real-time monitoring of the Nodo: overview counts, filters, payment search, detail timelines, per-creditor and per-station drill-down, and the activations-vs-outcomes analytics (DR use cases 1, 3–7, 12). The legacy implementation loads every payment active in the window into memory and aggregates in Java, which does not scale to ~4M attempts per day. Scope is reduced to windows of at most 24 hours, computed on raw projection data without pre-aggregation; older data is used only to open a single payment. A future history view will read from sources that already aggregate (ADX, NDP DB).

## What Changes

- Read endpoints under `/api`: `overview`, `payments`, `attempts`, `payments/{pa}/{nav}`, `token-lookup`, `creditors`, `creditors/{pa}`, `creditors/{pa}/stations`, `analytics/activations-outcomes`, `serviceIdentifiers`.
- Legacy window semantics kept: entities active in the window, shown with their current state.
- Strict query validation, a common error body, `Cache-Control: no-store`.
- **FIX (performance):** aggregates are computed in the database on the window only (max 24 hours), cached 5 s; lists use keyset pagination and require a window unless PA and NAV are given.
- **CHANGE:** the attempt carries the clear `paymentToken`, visible to every operator; durations use nearest-rank percentiles.
- **Removed:** `/api/catalog`, `/api/freshness`, `/api/me`, `POST /api/attempts/{id}/reveal`, `/internal/**`, creditor-restricted callers, the server-side cursor store, windows longer than 24 hours.

## Capabilities

### New Capabilities
- `observability-query-api`: read API over the projection, aggregates and analytics.

### Modified Capabilities
- None.

## Impact

- New controllers, query services and SQL aggregate queries; Caffeine cache.
- OpenAPI document regenerated (`openapi/openapi.json`); the frontend is adapted afterwards.
- Depends on `re-ingestion` (projection, freshness) and `primitive-monitoring` (overview primitives, analytics outcomes).

