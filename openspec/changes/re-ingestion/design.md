# Design

## Context

- Requirements: `specs/re-ingestion/spec.md`. Store: change `observability-store`.
- Legacy sources to port: `ingestion/AdmissionFilter`, `ReMessage`, `EventTime`, `PaymentFsm`, `ReIngestionService`, `IngestionProjectionWriter` (without the outbox and sync parts), `ReEventHubConsumer`. The legacy FSM tests are the characterization baseline.
- The legacy writer also writes the outbox. That part moves to `live-updates`.

## Goals / Non-Goals

**Goals:** same projection results as legacy for every FSM case, no event loss, real freshness.

**Non-Goals:** outbox and SSE (`live-updates`); primitive counting (`primitive-monitoring`, which plugs into the hand-off defined here); Online sync.

## Decisions

### D1 – Blocking retry inside the partition handler
The Event Hubs `EventProcessorClient` delivers the events of one partition sequentially. On a transient failure, the handler retries the same event in place with exponential backoff (1 s → 30 s max) and never returns until it succeeds. Since the handler does not return, later events are not processed and no later checkpoint can skip the failed one.
- A `HealthIndicator` in the readiness group reports `DOWN` when any partition has been retrying longer than `observability.ingestion.stuck-threshold` (default 2 min).
- **Alternative rejected:** stop and restart the processor on error. It adds more state, and the SDK may rebalance partitions in the meantime.
- **Legacy bug fixed:** the legacy handler swallowed the error and moved on, so the next checkpoint skipped the failed event.

### D2 – One transaction per event, idempotent claims
Each event is processed in one `@Transactional` unit:
1. `INSERT ... ON CONFLICT DO NOTHING` into the inbox; 0 rows inserted means a duplicate, and the unit ends as a no-op;
2. `INSERT INTO payment ... ON CONFLICT DO NOTHING`, then `SELECT ... FOR UPDATE` on the payment row, which provides the per-payment serialization;
3. FSM resolution and projection writes.

This removes the legacy "persist, flush, catch unique violation, retry the whole transaction" loop (`TransactionRetry`). Deadlocks and lock timeouts are handled by the D1 backoff.

The new payment row is inserted before the FSM accepts the event. If the event is then rejected, the transaction rolls back the payment together with everything else, so no empty payment remains.

### D3 – Pure FSM, ported 1:1
`PaymentFsm` stays a side-effect-free class with the three graphs and the path search. Its legacy unit tests are ported unchanged and act as characterization tests.

### D4 – Entity ids
`att_` and `rcp_` ids are computed exactly as in legacy (first 8 bytes of SHA-256, in hex), so ids stay stable and the frontend keeps working with them.

### D5 – Freshness
Changeset `0002-re-ingestion.sql` creates `projection_meta(id, last_processed_at, last_enqueued_at, gaps_detected)`. After each commit, the consumer updates this row, throttled to at most once every 5 s. The status is computed when the indicator is read:
- `GAP` when `now - last_processed_at` exceeds `gap-threshold`, or a partition is stuck (in-memory flag, acceptable with a single pod);
- `DELAYED` when `now - last_enqueued_at` exceeds `delayed-threshold`;
- `CURRENT` otherwise.

The `live-updates` change later adds its revision columns to this table.

### D6 – Hand-off to primitive monitoring
Admitted interface REQ/RESP events go to a `PrimitiveEventHandler` port. Until `primitive-monitoring` is implemented, a no-op implementation is used. The two slices are released together, so in production no primitive event is lost.

### D7 – Configuration
`observability.ingestion.enabled`, `connection-string`, `event-hub-name`, `consumer-group`, `checkpoint.storage-connection-string`, `checkpoint.container`, `stuck-threshold`, `freshness.delayed-threshold=60s`, `freshness.gap-threshold=300s`.

## Risks / Trade-offs

- [A permanently failing event blocks a partition] → This is visible through readiness DOWN and freshness `GAP`. An operator fixes the cause; data is never silently lost. Only unparseable bodies are skipped (as anomalies).
- [One transaction per event limits throughput] → The DR volumes are still to be defined. The performance test measures throughput; batching per partition can be added later without changing the specs.
- [Freshness thresholds are guesses] → They are configurable.

