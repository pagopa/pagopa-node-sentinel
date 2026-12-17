# Design

## Context

- Requirements: `specs/primitive-monitoring/spec.md`. This change plugs into the `PrimitiveEventHandler` port of `re-ingestion`.
- Legacy sources: `PrimitiveAdmission`, `PrimitiveDirection`, `PrimitiveIngestionService`, `PrimitiveTimeoutSweeper`, `PrimitiveLogic`, and migrations `0006`–`0008`, `0011`.

## Goals / Non-Goals

**Goals:** the same counts as legacy, with much less infrastructure code.

**Non-Goals:** the overview `primitives` section (`observability-query-api`); SSE deltas of the counters (`live-updates`).

## Decisions

### D1 – Schema (`0003-primitive-monitoring.sql`)
- `primitive_call`: id, `session_id`, `tipo_evento` (unique together), `request_at`, `response_at`, `service_identifier`, `direction`, `psp`, `canale`, `stazione`, `pa_fiscal_code varchar(11)`, `warned`, `created_at`, plus the partial index on overdue calls.
- `primitive_count`: unique on (bucket, service, primitive, direction, psp, canale, stazione).
- `primitive_warning`: indexed on (primitive, `called_at`).
- **Fix:** `pa_fiscal_code` was `varchar(64)` in legacy.

### D2 – Ingestion inside the batch transaction
- The handler runs inside the batch transaction of `re-ingestion` (batches of up to 200 events per partition).
- Call rows are created with `INSERT ... ON CONFLICT DO NOTHING`, then locked with `SELECT ... FOR UPDATE`, in (`session_id`, `tipo_evento`) order.
- Counter deltas are first summed in memory per counter key for the whole batch, then applied with one `INSERT ... ON CONFLICT DO UPDATE SET requests = requests + ?, ...` per key, in key order. Concurrent instances therefore touch each hot counter row once per batch and cannot deadlock.
- **Rationale:** the legacy freeze came from hot rows updated once per event; one upsert per key per batch keeps lock time short.

### D3 – Sweeper
- `@Scheduled(fixedDelay = 2s)`.
- Each batch is one transaction: `SELECT ... WHERE NOT warned AND response_at IS NULL AND request_at <= now-10s AND created_at <= now-10s ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED`. The batch flags the calls, increments `warnings` and inserts the warning details.
- The sweeper loops until no more rows are found, then deletes call rows older than 5 minutes in batches, also with `SKIP LOCKED`.
- **Replaces:** the legacy per-chunk `lock_timeout`, `statement_timeout`, JTA timeout and time budget. With `SKIP LOCKED` the sweeper never waits on ingestion.

### D4 – Warning list pagination
- Keyset on (`called_at DESC`, `id DESC`); the cursor encodes the last key as opaque Base64.
- **Simplification:** the legacy server-side cursor store with a TTL is replaced by a stateless keyset cursor, so `410 CURSOR_EXPIRED` cannot happen on this endpoint.

### D5 – Retention
The `observability-store` retention job gains three steps: `primitive_count` older than 60 days, `primitive_warning` older than 60 days, and `primitive_call` older than 5 minutes (as a backstop to the sweeper).

## Risks / Trade-offs

- [High volume of interface events] → One upsert per counter key per batch; throughput is measured in the `re-ingestion` performance test.
- [Counter and warning tables grow over 60 days] → Same retention as the other tables (decision 19); to be reduced if their size grows too much.
- [Requests whose response never arrives keep a call row for up to 5 minutes] → This bounds the table to roughly 5 minutes of traffic.

