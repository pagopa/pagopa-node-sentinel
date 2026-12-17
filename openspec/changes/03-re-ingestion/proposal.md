# Proposal

## Why

Nodo Sentinel builds its payment projection from Registro Eventi (RE) state-change events on Event Hubs (DR use cases 1, 5, 6). The legacy consumer has a data-loss bug: a failed event is skipped as soon as a later event of the same partition is checkpointed. It also never computes data freshness: the status is always `CURRENT`.

## What Changes

- Consume `nodo-dei-pagamenti-re` from Event Hubs, with blob checkpoints, behind an enable flag.
- Admit only `CAMBIO_STATO` events with a `payment_`, `position_` or `receipt_recipient_` status. Hand `INTERFACCIA` REQ/RESP events to primitive monitoring. Drop everything else.
- Deduplicate through the inbox, validate correlation keys, convert event time from Europe/Rome to UTC.
- Resolve each entity through its FSM: no regressions, no duplicates, predecessors inferred only when the path is unique, late events correct inferred rows in place.
- Record ingestion anomalies by explicit type. **FIX:** `VALUE_CONFLICT` and `AMBIGUOUS_FSM` are separate types, and the payment token is recorded.
- **NEW:** events are processed in batches per partition (one transaction per batch, payment locks in key order), sized for ~3.5k ev/s.
- **FIX:** a failed event blocks its partition and is retried; it is never skipped. Readiness goes DOWN while ingestion is stuck.
- **FIX:** freshness (`CURRENT`/`DELAYED`/`GAP`) is computed from the real ingestion lag of every partition, across instances.
- Removed from legacy: the Online sync writers (`reconcileLogical`, `reconcileAttempt`) behind the deleted `/internal/observability/sync/*` endpoints.

## Capabilities

### New Capabilities
- `re-ingestion`: consumption of RE events and their projection into payments, attempts and recipients, with deduplication, FSM ordering, anomalies and freshness.

### Modified Capabilities
- None.

## Impact

- Dependencies: `azure-messaging-eventhubs`, `azure-messaging-eventhubs-checkpointstore-blob`.
- New changeset `0002-re-ingestion.sql` (`ingestion_partition`).
- Helm: `OBSERVABILITY_RE_INGESTION`, `OBSERVABILITY_EVENTHUB_NAMESPACE`, `OBSERVABILITY_EVENTHUB_NAME`, `OBSERVABILITY_EVENTHUB_CONSUMER_GROUP`, `OBSERVABILITY_CHECKPOINT_BLOB_ENDPOINT`, `OBSERVABILITY_CHECKPOINT_CONTAINER`; no connection-string secrets (workload identity).
- Depends on `observability-store`.

