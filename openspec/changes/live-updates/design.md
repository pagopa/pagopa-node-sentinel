# Design

## Context

- Requirements: `specs/live-updates/spec.md`. DR sequence "Consultazione del dettaglio pagamento con aggiornamento live".
- Legacy sources: `sse/OutboxPublisher`, `SseHub`, `SseClient`, `AggregateDeltaBuilder`, `HistoryEntry`; `repository/OutboxSequencer`; `resources/EventsResource`; `dto/SseContract`; `IngestionProjectionWriter.writeOutbox`, `recordPrimitiveChanges`, `recordRetentionChange`.
- The service runs as a single pod.

## Goals / Non-Goals

**Goals:** the legacy wire protocol (frontend compatibility), plus `list.changed`; simpler sequencing.

**Non-Goals:** multi-instance fan-out (DR evolution 1).

## Decisions

### D1 – Outbox row content (`0005-live-updates.sql`)
`outbox_event` has the columns:
- `id`, `sequence_no` (nullable until sequenced), `aggregate_revision`;
- `pa_fiscal_code`, `notice_number`, `payment_revision`;
- `payment_changes` (JSON), `primitive_changes` (JSON);
- `payment_before`, `payment_after` (JSON states);
- `published`, `created_at`, `published_at`.

`projection_meta` gains `aggregate_revision`, `last_sequence` and `last_published_at`.
- **Fix:** the legacy columns `suppress_payment` and `payment_state_format` are dropped. They were only migration compatibility for earlier row formats.

### D2 – Sequencing in the publisher tick
- With a single pod, the scheduled publisher (`fixedDelay = 500 ms`) is the only sequencer.
- In one transaction it locks `projection_meta` (`FOR UPDATE`), selects up to 5000 unsequenced rows `ORDER BY id`, and assigns `sequence_no` and `aggregate_revision`.
- Rows of the same payment are ordered by `id` because of the per-payment lock (re-ingestion D2). Rows of different payments get a sequence in commit order, because only committed rows are visible to the sequencer.
- **Simplification:** the legacy time budget, `lock_timeout` and `statement_timeout`, and the "skip if meta busy" branch are removed.

### D3 – Coalescing and per-subscriber derivation
- For each published batch, the hub takes the first `before` and the last `after` of every changed payment.
- For each aggregate subscriber, it computes signed differences: the sections of `after` matching the scope minus those of `before`.
- Primitive deltas are summed.
- `payment.delta` rows are forwarded unchanged to the matching payment and payment-list subscribers.
- The aggregate projection functions are shared with `observability-query-api`, in their in-memory variant for a single payment, so snapshot and delta always agree.

### D4 – SSE transport
- Spring MVC `SseEmitter`, one per subscriber, with no timeout; virtual threads (Java 25) are used for sending.
- Response header `X-Accel-Buffering: no`.
- The heartbeat is a scheduled comment.
- Replay history is a bounded in-memory deque (100 events / 5 min).
- The event id is opaque: Base64 of (aggregate revision, scope hash).

### D5 – Retention
The retention job deletes published rows whose `published_at` is older than 1 day.

## Risks / Trade-offs

- [In-memory replay is lost on restart] → Clients receive 410 with `resync` and reload the snapshot (DR BC table). Accepted for phase 1.
- [Slow subscribers] → Each emitter has a bounded send queue. When the queue overflows, the stream is closed and the client reconnects and resyncs.
- [Delta derivation drifts from the snapshot] → The same projection functions are used for both, and a property test checks snapshot(R) + deltas = snapshot(R').

