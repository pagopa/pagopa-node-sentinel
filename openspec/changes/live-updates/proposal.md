# Proposal

## Why

The DR requires push updates: no polling, changes visible within seconds (use case 2), with a transactional outbox so that no change is lost or published before it is committed. The legacy service implements this for a single instance only, keeps published rows for 60 days and never implemented `list.changed`. The re-engineered service scales horizontally (decision 10), so delivery must work on every instance.

## What Changes

- The projection writers (`re-ingestion`, `primitive-monitoring`, retention) write an outbox row in the same transaction as the change, with the payment state before and after the change and the payment delta.
- One instance at a time (advisory lock) assigns a global sequence and aggregate revision in commit order. Every instance tails the outbox by sequence, coalesces each batch and fans it out to its own SSE clients.
- `GET /api/events` (SSE) with scopes `payment`, `payment-list`, `creditor-list`, `overview`, `creditor`. Events: `ready`, `payment.delta`, `aggregate.delta` (with `durationSnapshot`), `list.changed`, plus heartbeats. Replay through `Last-Event-ID` (in memory per instance: 100 events / 5 min), otherwise `410 SSE_CURSOR_EXPIRED`.
- **NEW:** `creditor-list` scope and `list.changed` on list scopes, as the console expects.
- **FIX:** outbox partitioned by day and kept 1 day instead of 60 days.
- **Removed:** the `station` scope, `published` flags and `lastPublishedAt` (unused by the console).

## Capabilities

### New Capabilities
- `live-updates`: transactional outbox, sequencing and SSE delivery of projection changes.

### Modified Capabilities
- None.

## Impact

- Changeset `0005-live-updates.sql`: partitioned `outbox_event`, `projection_meta`.
- APIM and HAProxy must not buffer `text/event-stream`.
- Depends on `observability-store` (partition management) and `observability-query-api` (shared projection functions, snapshot cache).

