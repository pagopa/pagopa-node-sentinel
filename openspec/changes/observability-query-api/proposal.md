# Proposal

## Why

Operators need the console read API: overview counts, filters, payment search, detail timelines, per-creditor and per-station drill-down, and the activations-vs-outcomes analytics (DR use cases 1, 3–7, 12). The legacy implementation loads every payment active in the window into memory and aggregates in Java. Over a 60-day window this does not scale, and it contradicts the DR principle of reading pre-aggregated data with no synchronous scans.

## What Changes

- Read endpoints under `/api`: `catalog`, `freshness`, `overview`, `payments`, `attempts`, `payments/{pa}/{nav}`, `token-lookup`, `creditors`, `creditors/{pa}`, `creditors/{pa}/stations`, `analytics/activations-outcomes`. Response shapes stay those of the legacy contract, so the existing frontend keeps working.
- Strict query validation, a common error body, `Cache-Control: no-store`.
- **FIX (performance):** aggregates are computed in the database, and lists use keyset pagination. Nothing is loaded wholesale into memory.
- **CHANGE:** the attempt carries the full `paymentToken`, visible to every operator. The masked `tokenDisplay` is removed.
- **Removed:** `GET /api/serviceIdentifiers` (already covered by `catalog.serviceIdentifiers`), `POST /api/attempts/{id}/reveal`, creditor-restricted callers, and the server-side cursor store.

## Capabilities

### New Capabilities
- `observability-query-api`: read API over the projection, aggregates and analytics.

### Modified Capabilities
- None.

## Impact

- New controllers, query services and SQL aggregate queries. Indexes are added in changeset `0004-query-indexes.sql` if the query plans require them.
- OpenAPI document regenerated (`openapi/openapi.json`).
- Depends on `re-ingestion` (projection, freshness) and `primitive-monitoring` (overview primitives, analytics outcomes).

