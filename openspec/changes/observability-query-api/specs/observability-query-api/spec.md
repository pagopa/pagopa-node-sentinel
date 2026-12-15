# Spec Delta

## Purpose

Defines the console read API of Nodo Sentinel: system overview, filtered lists, payment detail, creditor and station drill-down, and analytics, all computed over the projection.

## ADDED Requirements

### Requirement: API conventions
All endpoints SHALL be served under `/api`, return JSON with UTC ISO-8601 timestamps, and set `Cache-Control: no-store`. Errors SHALL have body `{code, message}`. An unknown, repeated or invalid query parameter SHALL return 400 `INVALID_REQUEST`.

#### Scenario: Unknown parameter
- **WHEN** a client calls `GET /api/payments?foo=1`
- **THEN** the response is 400 with code `INVALID_REQUEST`

#### Scenario: No caching
- **WHEN** any `/api` endpoint answers
- **THEN** the response carries `Cache-Control: no-store`

### Requirement: Time window
Windowed endpoints SHALL accept `from` and `to` (half-open [from, to)), defaulting to the last 60 minutes, with `to - from` at most 60 days. With `live=true`, the window SHALL be open on the right. Entities SHALL be included when they had at least one dated transition (or, for attempts, a start) inside the window; their state SHALL be the current one.

#### Scenario: Window too wide
- **WHEN** `from` and `to` are 61 days apart
- **THEN** the response is 400 `INVALID_REQUEST`

### Requirement: Functional filters
Lists and aggregates SHALL accept `paFiscalCode` (11 digits), `noticeNumber` (18 digits), `logicalState`, `attemptState` (known states), `serviceIdentifier`, `psp`, `canale`, `stazione`, `anomaliesOnly` and `unresolvedOnly` (true/false). The value `~unknown` SHALL select attempts whose dimension is missing. Attempt-level filters SHALL keep only matching attempts and drop payments left without one.

#### Scenario: Unknown PSP filter
- **WHEN** `psp=~unknown` is requested
- **THEN** only attempts without a PSP are returned

### Requirement: Derived flags
An attempt SHALL be a **warning** when its current state is `PAYMENT_UNKNOWN` or `PAYMENT_SEND_ERROR`. An entity SHALL have an **anomaly** when any of its transitions has basis `ANOMALY`. A payment SHALL be **unresolved** when one of its attempts is a warning, and anomalous when it or any child is anomalous.

#### Scenario: Unresolved payment
- **WHEN** a payment has one attempt in `PAYMENT_UNKNOWN`
- **THEN** it is listed with `warning` true and counted as unresolved

### Requirement: Aggregate filter policy
Aggregate endpoints SHALL accept at most one of `serviceIdentifier`, `psp`, `canale`, `stazione`, and `stazione` only together with `paFiscalCode`. Otherwise they SHALL return 400 `UNSUPPORTED_AGGREGATION`.

#### Scenario: Two dimensions
- **WHEN** `GET /api/overview?psp=A&canale=B` is called
- **THEN** the response is 400 `UNSUPPORTED_AGGREGATION`

### Requirement: Catalog
`GET /api/catalog` SHALL return the ordered logical and attempt states, the warning states, the unknown filter value, the aggregate filter policy, and the sorted distinct service identifiers, PSPs, channels and stations present in the projection.

#### Scenario: Catalog dimensions
- **WHEN** the projection holds attempts on service identifiers `NDP001` and `NDP004`
- **THEN** `serviceIdentifiers` is `["NDP001","NDP004"]`

### Requirement: Freshness endpoint
`GET /api/freshness` SHALL return the ingestion freshness: status, lag in seconds, `gapsDetected`, last processed time, last published time and observation time.

#### Scenario: Freshness read
- **WHEN** ingestion is current
- **THEN** the endpoint returns status `CURRENT`

### Requirement: Overview
`GET /api/overview` SHALL return, for the window and filters: payment and attempt counts; counts by logical, attempt and recipient state; unresolved counts; PSP, channel and recipient-station matrices by attempt state; traffic and transition trends; durations; anomaly counts; freshness; primitive counters; the projection revision.

#### Scenario: Snapshot of the system
- **WHEN** the window contains 2 payments with 3 attempts, one in `PAYMENT_UNKNOWN`
- **THEN** counts are payments 2 and attempts 3, and unresolved is payments 1 and attempts 1

### Requirement: Trend buckets
Traffic (started attempts, of which with estimated start) and transition trends (by entity, state and basis) SHALL be bucketed by 1 minute for windows up to 1 hour, 1 hour up to 1 day, 6 hours up to 7 days, and 1 day beyond. Transitions with basis `ANOMALY` SHALL be excluded from trends.

#### Scenario: One-day window
- **WHEN** the overview window is 24 hours
- **THEN** trend buckets are 1 hour wide

### Requirement: Durations
For each pair of consecutive dated transitions of an entity whose second transition falls inside the window, the overview SHALL report samples, average, median and 95th percentile duration in milliseconds, grouped by entity, from-state, to-state and basis. Negative durations SHALL be ignored.

#### Scenario: Duration sample
- **WHEN** an attempt moved from `PAYING` to `PAID` 2 s later within the window
- **THEN** the `PAYING`→`PAID` row counts that 2000 ms sample

### Requirement: Primitive counters in overview
The overview SHALL report requests, responses and warnings per service identifier, primitive and direction for the window. Only the `serviceIdentifier`, `psp`, `canale` and `stazione` filters SHALL apply to them.

#### Scenario: Primitive totals
- **WHEN** 10 `activatePaymentNoticeV2` requests with 1 warning fall in the window
- **THEN** the overview row for that primitive reports requests 10 and warnings 1

### Requirement: Payment list
`GET /api/payments` SHALL return payment summaries (key, current logical state, revision, `timelineIncomplete`, `hasAnomaly`, `warning`, attempt count), filtered, sorted by (PA, NAV) and paginated with `pageSize` (default 20, max 100) and an opaque `cursor`. An optional window SHALL restrict to active payments; without one, the whole retention SHALL be covered.

#### Scenario: Pagination
- **WHEN** 25 payments match and `pageSize=20`
- **THEN** the first page has 20 items and a `nextCursor`, and the second page has 5 items and no cursor

#### Scenario: Invalid cursor
- **WHEN** a malformed cursor is sent
- **THEN** the response is 400 `INVALID_REQUEST`

### Requirement: Attempt list
`GET /api/attempts` SHALL return matching attempts (id, payment key, `paymentToken`, service identifier, PSP, station, channel, start and basis, state, `warning`, `hasAnomaly`, `timelineIncomplete`, revision), sorted by attempt id with the same pagination as the payment list.

#### Scenario: Attempts by PSP
- **WHEN** `GET /api/attempts?psp=A` is called
- **THEN** only attempts of PSP `A` are returned

### Requirement: Payment detail
`GET /api/payments/{paFiscalCode}/{noticeNumber}` SHALL return the payment with its logical timeline, all its attempts with their timelines and `paymentToken`, all its recipients with their timelines, the derived flags and the projection revision. An unknown payment SHALL return 404 `NOT_FOUND`.

#### Scenario: Detail with timelines
- **WHEN** a known payment is requested
- **THEN** each timeline item has state, time, timestamp basis and trigger, in FSM order

### Requirement: Token lookup
`POST /api/token-lookup` with `{paymentToken, paFiscalCode?, noticeNumber?}` SHALL return the payment key, attempt id and revision of the attempt holding that token. A missing token or one longer than 256 characters SHALL return 400. No match SHALL return 404 `NOT_FOUND`. Query parameters SHALL be rejected.

#### Scenario: Token found
- **WHEN** an operator looks up an existing token
- **THEN** the response identifies its payment and attempt

### Requirement: Creditor drill-down
`GET /api/creditors` SHALL list creditors active in the window with started attempts, counts, logical states and unresolved counts, sorted by `sort=traffic` (default) or `unresolved`, paginated. `GET /api/creditors/{pa}` SHALL return the overview aggregate restricted to that creditor. `GET /api/creditors/{pa}/stations` SHALL list its stations with traffic, states and unresolved counts.

#### Scenario: Sort by unresolved
- **WHEN** `GET /api/creditors?sort=unresolved` is called
- **THEN** creditors are ordered by descending unresolved count

#### Scenario: Invalid sort
- **WHEN** `sort=foo` is sent
- **THEN** the response is 400 `INVALID_REQUEST`

### Requirement: Activations versus outcomes
`GET /api/analytics/activations-outcomes` SHALL compare, on the minute-aligned window: activations OK (attempts whose `PAYING` was triggered by `activatePaymentNotice` or V2), `sendPaymentOutcome` and V2 requests from the primitive counters, and their difference. It SHALL break down activated tokens without an accepted outcome by `mod3Cancel` cause, other cancellation cause, non-terminal state and other terminal state.

#### Scenario: Missing outcome
- **WHEN** 5 tokens were activated and 4 outcomes were received in the window
- **THEN** the difference is 1 and the token without an outcome appears in the breakdown

### Requirement: No full scans
Aggregate and list endpoints SHALL NOT load the whole set of payments of the window into memory. Aggregates SHALL be computed by the database, and lists SHALL read at most one page plus one row per request.

#### Scenario: Wide window
- **WHEN** the overview is requested over 60 days
- **THEN** the service memory use does not grow with the number of payments in the window

