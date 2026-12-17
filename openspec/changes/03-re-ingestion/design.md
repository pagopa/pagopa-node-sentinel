# Design

## Context

- Requirements: `specs/re-ingestion/spec.md`. Store: change `02-observability-store`.
- Sizing: 4M attempts/day × ~15 RE events (rarely up to 100). Ingestion is batched per Event Hubs partition (up to ~200 events per transaction, payment locks in key order, checkpoint after commit; on failure retry, then one event at a time to isolate the failing one); no event is ever skipped.
- Legacy sources to port: `ingestion/AdmissionFilter`, `ReMessage`, `EventTime`, `PaymentFsm`, `ReIngestionService`, `IngestionProjectionWriter` (without the outbox and sync parts), `ReEventHubConsumer`. The legacy FSM tests are the characterization baseline.
- Target load: ~60M RE events/day, ~700 ev/s average, ~3.5k ev/s design peak, ~5k ev/s catch-up. The service runs with several instances; Event Hubs assigns each partition to one instance.

## Goals / Non-Goals

**Goals:** same projection results as legacy for every FSM case, no event loss, real freshness, throughput for the design peak.

**Non-Goals:** outbox and SSE (`live-updates`); primitive counting (`primitive-monitoring`, which plugs into the hand-off defined here); Online sync.

## Decisions

### D1 – Batch processing per partition

- The `EventProcessorClient` delivers batches per partition (`maxBatchSize` = `sentinel.ingestion.batch-size`, default 200; `maxWaitTime` 500 ms).
- One transaction per batch:
  1. multi-row `INSERT ... ON CONFLICT DO NOTHING RETURNING` into the inbox; already-known events are skipped;
  2. `INSERT INTO payment ... ON CONFLICT DO NOTHING` for the new keys, then `SELECT ... FOR UPDATE` on all payments of the batch **ordered by (PA, NAV)**, so that two instances never deadlock;
  3. FSM resolution and projection writes, event by event in partition order;
  4. commit, then checkpoint the last event of the batch.
- **Rationale:** at ~3.5k ev/s one transaction per event means thousands of commits per second; batching divides commits and round trips by the batch size.
- **Legacy removed:** the "persist, flush, catch unique violation, retry" loop (`TransactionRetry`).

### D2 – Retry, isolation, no skip

- A failed batch is retried with exponential backoff (1 s → 30 s). After `sentinel.ingestion.batch-attempts` (default 3) failures, the batch is replayed one event per transaction. Events before the failing one are committed and checkpointed; the failing event is retried with backoff and blocks the partition.
- The handler never returns before the events succeed, so no later checkpoint can skip a failed event.
- A `HealthIndicator` in the readiness group reports `DOWN` when a partition owned by the instance has been retrying longer than `sentinel.ingestion.stuck-threshold` (default 2 min).
- **Legacy bug fixed:** the legacy handler swallowed the error and moved on, so the next checkpoint skipped the failed event.

### D3 – Pure FSM, ported 1:1

`PaymentFsm` stays a side-effect-free class with the three graphs and the path search. Its legacy unit tests are ported unchanged as characterization tests.

### D4 – Entity ids

`att_` and `rcp_` ids are computed as in legacy (first 8 bytes of SHA-256, in hex).

### D5 – Freshness across instances

- Changeset `0002-re-ingestion.sql` creates `ingestion_partition(event_hub, partition_id, owner, last_processed_at, last_enqueued_at, stuck_since)`.
- Each instance updates the rows of the partitions it owns after commit, throttled to at most once every 5 s per partition, and sets `stuck_since` while a partition is retrying.
- Freshness is computed when read, over all rows:
  - `GAP` when `now - max(last_processed_at)` exceeds `gap-threshold`, or any `stuck_since` is older than `stuck-threshold`;
  - `DELAYED` when `now - min(last_enqueued_at)` exceeds `delayed-threshold`;
  - `CURRENT` otherwise.
- **Removed:** `gapsDetected` (never read by the console).

### D6 – Hand-off to primitive monitoring

Admitted interface REQ/RESP events go to a `PrimitiveEventHandler` port, called inside the batch transaction. Until `primitive-monitoring` is implemented, a no-op implementation is used. The two slices are released together.

### D7 – Configuration

`sentinel.ingestion.enabled`, `fully-qualified-namespace`, `event-hub-name`, `consumer-group`, `checkpoint.blob-endpoint`, `checkpoint.container`, `batch-size=200`, `batch-attempts=3`, `stuck-threshold=2m`, `freshness.delayed-threshold=60s`, `freshness.gap-threshold=300s`.

- Event Hubs and the checkpoint Blob container are reached with the pod workload identity (`DefaultAzureCredential`); no connection-string secrets. The identity needs `Azure Event Hubs Data Receiver` on the hub and `Storage Blob Data Contributor` on the container.

### D8 – Runtime on a single deployment

- Dedicated consumer group `nodo-sentinel` (the legacy consumer keeps its own until cutover).
- Load balancing strategy `GREEDY`: after a scale event an instance claims its share of partitions at once instead of one per cycle, which shortens the ingestion pause during rebalancing. Helm keeps a stable `minReplica` and a long scale-down cooldown (`01-platform-hardening` D9) to make rebalancing rare.
- Instances that own no partition (more replicas than partitions) still serve the API; the partition count of the hub is a prerequisite to read before sizing `maxReplica`.
- Writes use Spring Data JPA with Hibernate batching (`02-observability-store` D7). The inbox claim and payment creation are native `INSERT ... SELECT unnest(:keys) ... ON CONFLICT DO NOTHING RETURNING` queries (one round trip per batch); payment locks are a native `SELECT ... ORDER BY pa_fiscal_code, notice_number FOR UPDATE`.

## Risks / Trade-offs

- [A permanently failing event blocks a partition] → Visible through readiness DOWN and freshness `GAP`. Only unparseable bodies are skipped (as anomalies).
- [Hot payment locked by two instances] → Lock order by key avoids deadlocks; waits last one batch at most.
- [Large batches hold payment locks longer] → Batch size is configurable; the performance test sets the default.
- [Freshness thresholds are guesses] → They are configurable.

