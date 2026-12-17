# Spec Delta

## Purpose

Defines how Nodo Sentinel consumes Registro Eventi (RE) events from Event Hubs and projects them into logical payments, attempts and receipt recipients, reliably and without regressions.

## ADDED Requirements

### Requirement: Event Hubs consumption

When enabled by configuration, the service SHALL consume the RE event hub with a dedicated consumer group and persist partition checkpoints in blob storage. When disabled, or when connection settings are missing, the service SHALL start without consuming and log the reason.

#### Scenario: Ingestion disabled

- **WHEN** the service starts with ingestion disabled
- **THEN** no event is consumed and the read API stays available

### Requirement: Checkpoint after commit

A partition checkpoint SHALL advance only after the events up to it have been fully processed and their database transaction committed.

#### Scenario: Crash between commit and checkpoint

- **WHEN** the service stops after committing a batch but before checkpointing it
- **THEN** the batch is redelivered after restart and its reprocessing changes nothing

### Requirement: No event skipped on failure

When processing fails for a transient reason (for example, the database is unavailable), the service SHALL retry with backoff. It SHALL NOT process or checkpoint later events of that partition until the failed events succeed. While a partition owned by an instance has been stuck longer than a configured threshold, the readiness of that instance SHALL report `DOWN`.

#### Scenario: Database outage

- **WHEN** the database is unavailable while events are arriving
- **THEN** no event of the affected partition is checkpointed, and after the database recovers all events are applied in partition order

#### Scenario: Stuck partition

- **WHEN** an event keeps failing beyond the stuck threshold
- **THEN** `/actuator/health/readiness` of the instance owning the partition returns `DOWN`

### Requirement: Unparseable events

An event whose body cannot be parsed as an RE message SHALL be recorded as anomaly `MALFORMED_EVENT` and checkpointed, so that it cannot block the partition.

#### Scenario: Malformed body

- **WHEN** an event body is not valid JSON
- **THEN** a `MALFORMED_EVENT` anomaly is recorded and the next events are processed

### Requirement: Admission filter

An event SHALL be projected only when `esito` is `CAMBIO_STATO`, `categoriaEvento` is not `INTERFACCIA`, and `status` starts with `receipt_recipient_` (recipient), `payment_` (attempt) or `position_` (logical payment). The prefix SHALL be removed to obtain the state. `INTERFACCIA` events with `sottoTipoEvento` `REQ` or `RESP` SHALL be handed to primitive monitoring. Any other event SHALL be dropped without trace.

#### Scenario: Attempt state change

- **WHEN** a `CAMBIO_STATO` event with status `payment_PAID` arrives
- **THEN** state `PAID` is applied to the attempt identified by its `paymentToken`

#### Scenario: Non-admitted event

- **WHEN** an event with `esito` other than `CAMBIO_STATO` and not an interface REQ/RESP arrives
- **THEN** nothing is persisted, not even an inbox entry

### Requirement: Deduplication

Every admitted event SHALL be recorded in the inbox under its Event Hubs enqueued time and its `uniqueId`. When `uniqueId` is missing or longer than 128 characters, the key SHALL be a hash of event hub, partition and sequence number. An event whose key is already in the inbox SHALL be a no-op.

#### Scenario: Redelivered event

- **WHEN** an event with an already recorded `uniqueId` is redelivered
- **THEN** the projection is unchanged and no anomaly is recorded

### Requirement: Correlation key validation

An admitted event SHALL be rejected as anomaly `MISSING_KEYS` when `idDominio` is not 11 digits, when `noticeNumber` is not 18 digits, or, for attempt events, when `paymentToken` is blank or longer than 128 characters. A rejected event SHALL NOT change the projection.

#### Scenario: Invalid notice number

- **WHEN** an admitted event has a 17-digit `noticeNumber`
- **THEN** a `MISSING_KEYS` anomaly is recorded and no payment is created

### Requirement: Unknown state

An admitted event whose state is not part of its entity's FSM SHALL be recorded as anomaly `UNKNOWN_STATE` and SHALL NOT change the projection.

#### Scenario: Unknown attempt state

- **WHEN** an event with status `payment_FOO` arrives
- **THEN** an `UNKNOWN_STATE` anomaly is recorded

### Requirement: Event time conversion

The event time SHALL be read from `dataOraEvento` (`yyyy-MM-dd'T'HH:mm:ss.SSS`, Europe/Rome local time) and stored in UTC. In the autumn repeated hour, the first occurrence SHALL be used. A time in the spring-forward gap SHALL be shifted forward and recorded as anomaly `NONEXISTENT_LOCAL_TIME`. A missing or unparseable time SHALL leave the transition time empty with timestamp basis `ANOMALY`, and the transition SHALL still be applied.

#### Scenario: Summer time

- **WHEN** `dataOraEvento` is `2026-07-01T12:00:00.000`
- **THEN** the stored time is `2026-07-01T10:00:00Z`

#### Scenario: Missing time

- **WHEN** an admitted event has no `dataOraEvento`
- **THEN** the transition is applied with no time and basis `ANOMALY`

### Requirement: Entity state machines

Transitions SHALL follow these FSMs (state → allowed next states):
- **Logical:** INSERTED→PAYING; PAYING→INSERTED,PAID; PAID→NOTIFIED,NOTICE_STORED; NOTICE_STORED→NOTIFIED.
- **Attempt:** see scenario.
- **Recipient:** NOTICE_GENERATED→NOTICE_SENT; NOTICE_SENT→NOTIFIED,NOTICE_PENDING; NOTICE_PENDING→NOTICE_SENT.

#### Scenario: Attempt FSM

- **WHEN** attempt transitions are evaluated
- **THEN** the allowed moves are exactly: PAYING→CANCELLED,PAYMENT_RESERVED,PAID,PAID_NORPT,FAILED,FAILED_NORPT; PAYING_RPT→PAID,PAID_NORPT,FAILED,FAILED_NORPT,CANCELLED; PAYMENT_RESERVED→PAYMENT_SENT; PAYMENT_SENT→PAYMENT_ACCEPTED,PAYMENT_REFUSED,PAYMENT_UNKNOWN,PAYMENT_SEND_ERROR; PAYMENT_ACCEPTED→PAID; PAYMENT_REFUSED→CANCELLED; PAYMENT_SEND_ERROR→CANCELLED; PAYMENT_UNKNOWN→PAID,CANCELLED; PAID_NORPT→PAID,NOTICE_GENERATED,NOTICE_STORED; CANCELLED_NORPT→CANCELLED,PAID,PAID_NORPT,FAILED,FAILED_NORPT; FAILED_NORPT→FAILED; PAID→NOTICE_GENERATED,NOTICE_STORED; NOTICE_GENERATED→NOTICE_SENT,NOTICE_STORED; NOTICE_SENT→NOTIFIED; NOTICE_STORED→NOTIFIED; CANCELLED, FAILED and NOTIFIED are terminal

### Requirement: Order by FSM, not by arrival

The order of an entity's timeline SHALL be determined by its FSM, never by arrival order or timestamps. A state equal to the current one, or not reachable from it, SHALL be ignored, so a terminal entity is never reopened.

#### Scenario: Late regression

- **WHEN** an attempt in `CANCELLED` receives `PAYMENT_SENT`
- **THEN** the projection is unchanged

#### Scenario: Duplicate state

- **WHEN** an attempt in `PAID` receives `PAID` again with a different `uniqueId`
- **THEN** the projection is unchanged

### Requirement: Predecessor inference

When the event state is reachable from the current state through exactly one path, the intermediate states SHALL be appended first with basis `INFERRED`. When several paths exist, only the event state SHALL be appended, the entity SHALL be flagged `timeline_incomplete`, and anomaly `AMBIGUOUS_FSM` SHALL be recorded.

#### Scenario: Out-of-order arrival

- **WHEN** an attempt in `PAYING` receives `PAYMENT_SENT`
- **THEN** `PAYMENT_RESERVED` (INFERRED) and `PAYMENT_SENT` (SOURCE_EVENT) are appended in that order

#### Scenario: Ambiguous path

- **WHEN** an entity receives a state reachable through two different paths
- **THEN** only that state is appended, `timeline_incomplete` is true and an `AMBIGUOUS_FSM` anomaly is recorded

### Requirement: Late event corrects inferred data

A late event for a state already present as `INFERRED` SHALL update that transition in place (time, basis `SOURCE_EVENT`, trigger) without adding a row. For attempts, a late `PAYING` SHALL also replace an inferred `attempt_started_at` and bring the retention expiry forward accordingly.

#### Scenario: Late PAYING

- **WHEN** an attempt created from `PAID` (start inferred) later receives `PAYING`
- **THEN** its inferred `PAYING` transition and its start time take the event time, with basis `SOURCE_EVENT`

### Requirement: First observation of an attempt

A new attempt SHALL start complete only from `PAYING`. A first `PAYMENT_RESERVED` SHALL start there. A first later `PAYMENT_*` state SHALL infer `PAYMENT_RESERVED`, and `PAYMENT_SENT` when needed. Any other first state SHALL be applied alone. In every case except `PAYING`, the attempt SHALL be flagged `timeline_incomplete`.

#### Scenario: Attempt first seen as PAYMENT_UNKNOWN

- **WHEN** the first event of an attempt is `PAYMENT_UNKNOWN`
- **THEN** its timeline is PAYMENT_RESERVED (INFERRED), PAYMENT_SENT (INFERRED), PAYMENT_UNKNOWN, and it is flagged incomplete

### Requirement: First observation of a logical payment or recipient

A logical state SHALL start complete from `INSERTED` or `PAYING`. A first `PAID` SHALL infer `PAYING`. A first recipient state SHALL start from `NOTICE_GENERATED`, inferring predecessors only when the path is unique. Any other first state SHALL be applied alone and flagged `timeline_incomplete`.

#### Scenario: Logical payment first seen as PAID

- **WHEN** the first `position_*` event of a payment is `position_PAID`
- **THEN** its logical timeline is PAYING (INFERRED), PAID

### Requirement: Payment creation

The logical payment (PA, NAV) SHALL be created on the first accepted event of any of its entities. A payment created from an attempt or recipient event SHALL have no logical state and SHALL be flagged `timeline_incomplete` until its first accepted `position_*` event.

#### Scenario: Attempt before position

- **WHEN** the first event of a payment is `payment_PAYING`
- **THEN** the payment exists with no logical state, `timeline_incomplete` true, and one attempt in `PAYING`

### Requirement: Entity identity

Attempts SHALL be identified by `paymentToken`, recipients by `stazione_recipient` (parsed from `info`). Their public ids SHALL be stable hashes: `att_` + 16 hex characters of SHA-256(token), and `rcp_` + 16 hex characters of SHA-256(PA|NAV|station).

#### Scenario: Stable attempt id

- **WHEN** two events with the same `paymentToken` are applied
- **THEN** they update the same attempt, with the same `att_` id

#### Scenario: Recipient discriminator

- **WHEN** a `receipt_recipient_NOTICE_SENT` event carries `info` `stazione_recipient=77777777777_01`
- **THEN** it updates the recipient whose `stazione_recipient` is `77777777777_01`

### Requirement: Attempt dimensions

`serviceIdentifier`, `psp`, `stazione` and `canale` SHALL be taken from the first event that carries them. A later event with a different non-empty value SHALL NOT overwrite the stored value and SHALL be recorded as anomaly `VALUE_CONFLICT`.

#### Scenario: Conflicting PSP

- **WHEN** an attempt with psp `A` receives an event with psp `B`
- **THEN** psp stays `A` and a `VALUE_CONFLICT` anomaly is recorded

### Requirement: Attempt start and retention anchor

`attempt_started_at` SHALL be the time of the `PAYING` event (basis `SOURCE_EVENT`). Otherwise it SHALL be the time of the first observed event (basis `INFERRED`), or empty (basis `ANOMALY`) when the time is missing. `expires_at` SHALL be the start plus 60 days, or the first observation plus 60 days when the start is empty.

#### Scenario: Retention anchor

- **WHEN** an attempt starts with a `PAYING` event at time T
- **THEN** its `expires_at` is T + 60 days

### Requirement: Projection revision

Every accepted change SHALL increment the payment's `projection_revision` by 1, in the same transaction as the change.

#### Scenario: Revision increments

- **WHEN** an event appends a transition to a payment at revision 4
- **THEN** the payment revision becomes 5

### Requirement: Serialized writes per payment

Changes to the same payment SHALL be serialized, so that concurrent events of one payment never interleave and transitions keep their append order. Different payments SHALL be processed concurrently.

#### Scenario: Concurrent events of one payment

- **WHEN** two partitions deliver events of the same payment at the same time
- **THEN** both are applied one after the other and the timeline order follows the FSM

### Requirement: Anomaly log

Each anomaly SHALL record its type (`MISSING_KEYS`, `UNKNOWN_STATE`, `NONEXISTENT_LOCAL_TIME`, `VALUE_CONFLICT`, `AMBIGUOUS_FSM`, `MALFORMED_EVENT`, `MISSING_EVENT_TIME`), the event `uniqueId`, the valid correlation keys including `paymentToken`, a detail of at most 512 characters, and the record time.

#### Scenario: Anomaly content

- **WHEN** a `VALUE_CONFLICT` occurs on an attempt
- **THEN** the anomaly holds PA, NAV, payment token and a detail naming the field

### Requirement: Ingestion freshness

The service SHALL maintain, across all instances, a freshness indicator with: status, lag in seconds (now minus the enqueued time of the oldest last-processed event among partitions), last processed time and observation time. The status SHALL be `CURRENT` when lag is at most the delayed threshold (default 60 s), `DELAYED` above it, and `GAP` when no event has been processed for longer than the gap threshold (default 300 s) or any partition is stuck.

#### Scenario: Consumer behind

- **WHEN** the last processed event of a partition was enqueued 120 s ago and the others are current
- **THEN** the freshness status is `DELAYED` with lag 120

#### Scenario: No events

- **WHEN** no event has been processed for 10 minutes
- **THEN** the freshness status is `GAP`

#### Scenario: Stuck partition on another instance

- **WHEN** a partition owned by another instance is stuck
- **THEN** every instance reports freshness `GAP`

### Requirement: Batch processing

The service SHALL process the events of a partition in batches of at most a configured size (default 200) in one transaction. Within a batch, events SHALL be applied in partition order, and payment locks SHALL be acquired in payment key order. When a batch keeps failing after the configured attempts, its events SHALL be processed one per transaction, so that a single failing event is isolated and only that event blocks the partition.

#### Scenario: Batch committed

- **WHEN** a batch of 200 valid events is processed
- **THEN** all 200 changes are committed together and the checkpoint moves to the last event

#### Scenario: One failing event

- **WHEN** one event of a batch fails permanently
- **THEN** the events before it are committed and checkpointed, and the partition retries the failing event
