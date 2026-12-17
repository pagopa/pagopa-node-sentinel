# Tasks

## 1. Outbox

- [ ] 1.1 Add changeset `0005-live-updates.sql` (partitioned `outbox_event` registered in `pg_partman`, `projection_meta`) and the entities (design D1); verify the migration test passes
- [ ] 1.2 Write outbox rows from ingestion batches, primitive counting and retention in the same transaction, with tests showing that a rollback leaves no row; verify they pass

## 2. Sequencing and delivery

- [ ] 2.1 Implement the advisory-lock sequencer (design D2) with a commit-order test and a two-instance test (only one sequences); verify they pass
- [ ] 2.2 Implement the per-instance outbox tail (design D3) with a test showing two hubs delivering the same sequence; verify it passes

## 3. SSE hub

- [ ] 3.1 Implement `GET /api/events` scope validation and `ready`, with web tests for every scope and every invalid case; verify they pass
- [ ] 3.2 Implement `payment.delta` to `payment` subscribers and `list.changed` to `payment-list` and `creditor-list` subscribers; verify with end-to-end tests (event in, event out)
- [ ] 3.3 Implement `aggregate.delta` derivation and the throttled `durationSnapshot` (design D4), plus a property test checking snapshot + deltas = new snapshot; verify it passes
- [ ] 3.4 Implement the heartbeat, replay history, `Last-Event-ID` handling and `410 SSE_CURSOR_EXPIRED`, with tests; verify they pass

## 4. Docs

- [ ] 4.1 Document the SSE protocol (scopes, events, replay, multi-instance behaviour) in `README.md`; verify on dev through APIM and HAProxy that events arrive unbuffered and a stream idle for 5 minutes stays open thanks to the heartbeat

