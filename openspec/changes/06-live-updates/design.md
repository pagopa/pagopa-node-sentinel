# Design

## Context

- Requirements: `specs/live-updates/spec.md`. DR sequence "Consultazione del dettaglio pagamento con aggiornamento live". 
- Agreed constraints: horizontal scaling with single-instance jobs guarded by PostgreSQL advisory locks; outbox in daily partitions managed by `pg_partman`; the console uses `list.changed` on `payment-list` and the new `creditor-list` scope (up to 100 PA keys) and never subscribes to the `station` scope, which is dropped.
- Legacy sources: `sse/OutboxPublisher`, `SseHub`, `SseClient`, `AggregateDeltaBuilder`, `HistoryEntry`; `repository/OutboxSequencer`; `resources/EventsResource`; `dto/SseContract`; `IngestionProjectionWriter.writeOutbox`, `recordPrimitiveChanges`, `recordRetentionChange`.
- The service runs with several instances; every instance serves SSE clients.

## Goals / Non-Goals

**Goals:** the legacy wire protocol for the scopes the console uses, `list.changed` on list scopes, multi-instance delivery without extra infrastructure.

**Non-Goals:** cross-instance replay; the `station` scope (not used by the console).

## Decisions

### D1 – Outbox table (`0005-live-updates.sql`)
- `outbox_event`: `id`, `sequence_no` (null until sequenced), `aggregate_revision`, `pa_fiscal_code`, `notice_number`, `payment_revision`, `payment_changes` (JSON), `primitive_changes` (JSON), `payment_before`, `payment_after` (JSON states), `created_at`.
- Partitioned by day on `created_at` and managed by `pg_partman` (retention 1 day, partition drop), like the other partitioned tables. Partial index on `id WHERE sequence_no IS NULL`, index on `sequence_no`.
- `projection_meta(id, aggregate_revision, last_sequence)` holds the sequencing state.
- **Removed:** `published`, `published_at`, `last_published_at` (one consumer per instance, see D3; `lastPublishedAt` is not read by the console), legacy `suppress_payment` and `payment_state_format`.

### D2 – Sequencing by one instance
- Every 500 ms each instance tries `pg_try_advisory_xact_lock(<sequencer>)` inside the sequencing transaction; the winner locks `projection_meta`, selects up to 5000 unsequenced rows `ORDER BY id`, and assigns `sequence_no` and `aggregate_revision` in one transaction.
- Rows of the same payment are ordered by `id` because of the per-payment lock; rows of different payments are sequenced in commit order, because only committed rows are visible.
- **Simplification:** the legacy time budget, lock and statement timeouts and the "skip if meta busy" branch are removed.

### D3 – Delivery on every instance
- Each instance tails the outbox by `sequence_no` (`WHERE sequence_no > :last ORDER BY sequence_no LIMIT 5000`, every 500 ms), starting from the current `last_sequence` at startup.
- It coalesces each read batch and fans it out to its own subscribers. No message broker is needed.

### D4 – Coalescing and per-subscriber derivation
- For each batch, the hub takes the first `before` and the last `after` of every changed payment.
- `overview` and `creditor` subscribers receive signed differences: the sections of `after` matching the scope minus those of `before`. Primitive deltas are summed.
- `durationSnapshot` (full replacement) is recomputed with the overview duration query, at most every 10 s per distinct scope, through the snapshot cache.
- `payment` subscribers receive `payment.delta` unchanged; `payment-list` and `creditor-list` subscribers receive `list.changed` at most once per batch.
- The aggregate projection functions are shared with `observability-query-api`, so snapshot and delta agree.

### D5 – SSE transport
- Spring MVC `SseEmitter`, one per subscriber, no timeout; virtual threads for sending; header `X-Accel-Buffering: no`; heartbeat comment every 15 s. `GET /api/events` requires role `Reader`.
- Through APIM: the SSE operation policy of `01-platform-hardening` D2 forwards without buffering and with a long timeout; the heartbeat keeps the connection alive across APIM and HAProxy idle timeouts.
- Replay history: bounded in-memory deque per instance (100 events / 5 min). The event id is opaque: Base64 of (aggregate revision, scope hash). An unknown id (other instance, restart) returns `410` with `resync`.

## Risks / Trade-offs

- [Reconnection to another instance] → `410` + `resync`, the client reloads its snapshot. Accepted (DR BC table).
- [Every instance reads the whole outbox] → ~20M rows/day split in 500 ms batches, indexed by `sequence_no`; cheap for a few instances.
- [Slow subscribers] → Bounded send queue per emitter; on overflow the stream is closed and the client resyncs.
- [Delta derivation drifts from the snapshot] → Same projection functions; a property test checks snapshot(R) + deltas = snapshot(R').

