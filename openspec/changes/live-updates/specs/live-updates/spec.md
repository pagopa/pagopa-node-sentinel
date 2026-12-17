# Spec Delta

## Purpose

Delivers projection changes to the console in near real time over Server-Sent Events, with no change lost or published before commit, and with ordered revisions so clients can stay consistent.

## ADDED Requirements

### Requirement: Transactional outbox
Every visible projection change (payment or child transition, dimension acquisition, inferred-time correction, primitive counter change, retention removal) SHALL write one outbox row in the same transaction as the change. A rolled-back change SHALL never be published.

#### Scenario: Rollback
- **WHEN** a projection transaction fails after writing its outbox row
- **THEN** no delta for that change is ever published

### Requirement: Commit-order sequencing
Outbox rows SHALL receive a global sequence number and an aggregate revision in commit order, so a later-committed change never gets a lower sequence than an earlier one. Changes of the same payment SHALL keep their write order.

#### Scenario: Concurrent writers
- **WHEN** two payments are changed in transactions that commit in the order B, then A
- **THEN** the change of B has a lower sequence than the change of A

### Requirement: Publication
Every instance SHALL deliver sequenced rows to its subscribers at least every second, in sequence order, coalescing one read batch into at most one event per subscriber. Rows MAY be delivered again after a restart; clients discard them by revision.

#### Scenario: Latency
- **WHEN** an event changes a payment
- **THEN** subscribers of that payment receive the delta within a few seconds, whatever instance they are connected to

### Requirement: Event stream endpoint
`GET /api/events` SHALL open an SSE stream (`text/event-stream`) for one `scope`: `payment` (`paFiscalCode`, `noticeNumber`), `payment-list` (`keys`: up to 100 distinct `PA:NAV` pairs), `creditor-list` (`keys`: up to 100 distinct creditor fiscal codes), `overview` (window and filters as the overview, `live` allowed), `creditor` (`paFiscalCode`, window and filters). An invalid scope or parameter SHALL return 400 `INVALID_REQUEST`.

#### Scenario: Invalid scope
- **WHEN** a client opens `GET /api/events?scope=station`
- **THEN** the response is 400 `INVALID_REQUEST`

#### Scenario: Duplicate key
- **WHEN** `scope=payment-list` lists the same `PA:NAV` twice
- **THEN** the response is 400 `INVALID_REQUEST`

### Requirement: Ready event
The first event of a new stream SHALL be `ready`, with the scope, the current aggregate revision and, for windowed scopes, the resolved window. Changes committed after that revision SHALL be delivered on the stream.

#### Scenario: Snapshot alignment
- **WHEN** a client receives `ready` with revision R, then loads a snapshot with revision S ≥ R
- **THEN** applying only the deltas with revision greater than S gives the current state

### Requirement: Payment delta
Subscribers whose scope contains a changed payment SHALL receive `payment.delta` with the payment key, its projection revision and the changes: logical transitions, attempt changes (transitions, upsert, patch, transition corrections, warning), recipient changes, removed attempt and recipient ids, `deleted` and `timelineIncomplete`.

#### Scenario: New attempt transition
- **WHEN** an attempt of a watched payment moves to `PAID`
- **THEN** the subscriber receives a `payment.delta` whose attempt change lists the `PAID` transition and the new revision

### Requirement: Aggregate delta
Subscribers of `overview` and `creditor` scopes SHALL receive `aggregate.delta` with signed additive differences of every aggregate section (counts, state counts, unresolved, matrices, traffic, transition trends, anomalies, primitive counters), restricted to their window and filters, together with the current freshness. Durations SHALL be sent as `durationSnapshot`, a full replacement, at most every 10 seconds. Changes outside the scope SHALL produce no event.

#### Scenario: Count moves between states
- **WHEN** an attempt inside an overview window moves from `PAYING` to `PAID`
- **THEN** the overview subscriber receives `attemptStates` with `PAYING` -1 and `PAID` +1

### Requirement: List changed
Subscribers of `payment-list` SHALL receive `list.changed`, at most once per delivery batch, when one of their payments changes or is removed. Subscribers of `creditor-list` SHALL receive it when a payment of one of their creditors is created, changed or removed. The event SHALL carry no payment data.

#### Scenario: Watched payment changes
- **WHEN** a payment listed in a `payment-list` subscription receives a new attempt transition
- **THEN** that subscriber receives one `list.changed`

#### Scenario: Creditor activity
- **WHEN** a new payment of a creditor listed in a `creditor-list` subscription is created
- **THEN** that subscriber receives one `list.changed`

### Requirement: Heartbeat
The service SHALL send an SSE comment heartbeat every 15 seconds on every open stream.

#### Scenario: Idle stream
- **WHEN** no change happens for 20 seconds
- **THEN** the client receives at least one heartbeat

### Requirement: Replay on reconnection
Each event SHALL carry an opaque id. On reconnection with `Last-Event-ID` and the same scope, the instance SHALL replay the missed events when they are among its last 100 events and less than 5 minutes old, then send `ready`. Otherwise it SHALL return 410 `SSE_CURSOR_EXPIRED` with `resync: true`. A cursor issued for a different scope SHALL return 400.

#### Scenario: Short disconnection
- **WHEN** a client reconnects 10 s later to the same instance with its last event id
- **THEN** it receives the missed events in order, then `ready`

#### Scenario: Other instance or restart
- **WHEN** a client reconnects with an event id unknown to the instance
- **THEN** the response is 410 `SSE_CURSOR_EXPIRED` with `resync: true`

### Requirement: Outbox retention
Outbox rows SHALL be removed 1 day after their creation, by dropping daily partitions.

#### Scenario: Old outbox partition
- **WHEN** partition maintenance runs and an outbox partition is 2 days old
- **THEN** the partition is dropped
