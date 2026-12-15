# Tasks

## 1. Outbox

- [ ] 1.1 Add changeset `0005-live-updates.sql` and the entities (design D1); verify the migration test passes
- [ ] 1.2 Write outbox rows from ingestion, primitive counting and retention in the same transaction, with tests showing that a rollback leaves no row; verify they pass

## 2. Sequencing and publication

- [ ] 2.1 Implement the sequencer and publisher (design D2), marking rows published and updating `last_published_at`, with a commit-order test; verify it passes
- [ ] 2.2 Extend freshness with `lastPublishedAt`; verify the freshness test passes

## 3. SSE hub

- [ ] 3.1 Implement `GET /api/events` scope validation and `ready`, with web tests for every scope and every invalid case; verify they pass
- [ ] 3.2 Implement `payment.delta` fan-out to `payment` and `payment-list` subscribers; verify with an end-to-end test (event in, delta out)
- [ ] 3.3 Implement `aggregate.delta` derivation (design D3) and `list.changed`, plus a property test checking snapshot + deltas = new snapshot; verify it passes
- [ ] 3.4 Implement the heartbeat, replay history, `Last-Event-ID` handling and `410 SSE_CURSOR_EXPIRED`, with tests; verify they pass

## 4. Retention and docs

- [ ] 4.1 Extend the retention job to published outbox rows (design D5), with a test; verify it passes
- [ ] 4.2 Document the SSE protocol (scopes, events, replay) in `README.md` and check that APIM/HAProxy do not buffer `text/event-stream`

