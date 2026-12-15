# Proposal

## Why

The DR requires push updates: no polling, changes visible within seconds (use case 2), with a transactional outbox so that no change is lost or published before it is committed. The legacy service implements this. This re-engineering keeps the protocol and fixes two things: the outbox kept published rows for 60 days, and the `list.changed` event named in the DR was never implemented.

## What Changes

- The projection writers (`re-ingestion`, `primitive-monitoring`, retention) write an outbox row in the same transaction as the change. Each row carries the payment state before and after the change and the payment delta.
- A sequencer assigns a global sequence and aggregate revision in commit order. A publisher drains the outbox, coalesces each batch and fans it out over SSE.
- `GET /api/events` (SSE) with scopes `payment`, `payment-list`, `overview`, `creditor`, `station`. Events: `ready`, `payment.delta`, `aggregate.delta`, `list.changed`, plus heartbeats. Replay through `Last-Event-ID` (in memory: 100 events / 5 min), otherwise `410 SSE_CURSOR_EXPIRED`.
- **NEW (DR):** `list.changed` is sent to aggregate scopes when a matching payment enters or changes.
- **FIX:** published outbox rows are retained 1 day instead of 60 days.
- Freshness gains `lastPublishedAt`.

## Capabilities

### New Capabilities
- `live-updates`: transactional outbox, sequencing and SSE delivery of projection changes.

### Modified Capabilities
- None. The outbox writes in `re-ingestion` and `primitive-monitoring` are implementation hooks; their observable behaviour does not change.

## Impact

- Changeset `0005-live-updates.sql`: `outbox_event`, plus `aggregate_revision`, `last_sequence` and `last_published_at` on `projection_meta`.
- APIM and HAProxy must not buffer `text/event-stream`.
- Single-instance limitation, as in DR phase 1: SSE state lives in memory.

