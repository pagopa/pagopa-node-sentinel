# Spec Delta

## Purpose

Defines the console read API of Nodo Sentinel for real-time monitoring (windows up to 24 hours): system overview, filtered lists, payment detail, creditor and station drill-down, and analytics, computed on the raw projection.

## ADDED Requirements

### Requirement: API conventions
All endpoints SHALL be served under `/api`, require role `Reader`, return JSON with UTC ISO-8601 timestamps, and set `Cache-Control: no-store`. Errors SHALL be RFC 9457 problem documents with a `code` field (`api-access`). An unknown, repeated or invalid query parameter SHALL return 400 `INVALID_REQUEST`.

#### Scenario: Unknown parameter
- **WHEN** a client calls `GET /api/payments?foo=1`
- **THEN** the response is 400 with code `INVALID_REQUEST`

#### Scenario: No caching
- **WHEN** any `/api` endpoint answers
- **THEN** the response carries `Cache-Control: no-store`

### Requirement: Time window
Windowed endpoints SHALL accept `from` and `to` (half-open [from, to)), defaulting to the last 60 minutes, with `to - from` at most 24 hours. With `live=true`, the window SHALL be open on the right.

#### Scenario: Window too wide
- **WHEN** `from` and `to` are 25 hours apart
- **THEN** the response is 400 `INVALID_REQUEST`

### Requirement: Active in window
An entity SHALL be in the window when it had at least one dated, non-`ANOMALY` transition inside it, or, for attempts, a start inside it. A payment SHALL be in the window when it or one of its attempts or recipients is, and SHALL carry only its attempts and recipients in the window. The shown state SHALL be the current one.

#### Scenario: Activity in window
- **WHEN** an attempt started 2 hours ago and moved to `PAID` 10 minutes ago
- **THEN** it is in the last-hour window with state `PAID`

#### Scenario: No activity in window
- **WHEN** an attempt moved to `PAYMENT_UNKNOWN` 2 hours ago and had no event since
- **THEN** it is not in the last-hour window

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

### Requirement: Service identifiers
`GET /api/serviceIdentifiers` SHALL return the sorted service identifiers of the Nodo instances, read from configuration.

#### Scenario: Configured instances
- **WHEN** the configuration lists `NDP004` and `NDP001`
- **THEN** the response is `["NDP001","NDP004"]`

### Requirement: Overview
`GET /api/overview` SHALL return, for the window and filters: payment and attempt counts; counts by logical, attempt and recipient state; unresolved counts; PSP, channel and recipient-station matrices by state; traffic and transition trends; durations; anomaly counts; primitive counters; the ingestion freshness (status, lag in seconds, last processed time, observation time); the projection revision.

#### Scenario: Snapshot of the system
- **WHEN** the window contains 2 payments with 3 attempts, one in `PAYMENT_UNKNOWN`
- **THEN** counts are payments 2 and attempts 3, and unresolved is payments 1 and attempts 1

#### Scenario: Selected sections
- **WHEN** `GET /api/overview?sections=counts,trends` is called
- **THEN** only the counts and trends sections (plus freshness and revision) are computed and returned; an unknown section name returns 400 `INVALID_REQUEST`; without `sections` every section is returned

### Requirement: Trend buckets
Traffic (started attempts, of which with estimated start) and transition trends (by entity, state and basis) SHALL be bucketed by 1 minute for windows up to 1 hour and by 15 minutes beyond. Transitions with basis `ANOMALY` SHALL be excluded from trends.

#### Scenario: One-day window
- **WHEN** the overview window is 24 hours
- **THEN** trend buckets are 15 minutes wide

### Requirement: Durations
For each pair of consecutive dated transitions of an entity whose second transition falls inside the window, the overview SHALL report samples, average, median and 95th percentile duration in milliseconds, grouped by entity, from-state, to-state and basis. Percentiles SHALL be nearest-rank (an observed sample, index `ceil(p*n)-1`). Negative durations SHALL be ignored. A duration with at least one inferred end SHALL have basis `INFERRED`.

#### Scenario: Duration sample
- **WHEN** an attempt moved from `PAYING` to `PAID` 2 s later within the window
- **THEN** the `PAYING`→`PAID` row counts that 2000 ms sample

#### Scenario: Nearest-rank
- **WHEN** the samples are 1000, 2000 and 10000 ms
- **THEN** the median is 2000 ms and the 95th percentile is 10000 ms

### Requirement: Primitive counters in overview
The overview SHALL report requests, responses and warnings per service identifier, primitive and direction for the window. Only the `serviceIdentifier`, `psp`, `canale` and `stazione` filters SHALL apply to them.

#### Scenario: Primitive totals
- **WHEN** 10 `activatePaymentNoticeV2` requests with 1 warning fall in the window
- **THEN** the overview row for that primitive reports requests 10 and warnings 1

### Requirement: Payment list
`GET /api/payments` SHALL return payment summaries (key, current logical state, revision, `timelineIncomplete`, `hasAnomaly`, `warning`, attempt count), filtered, sorted by (PA, NAV) and paginated with `pageSize` (default 20, max 100) and an opaque `cursor`. A window SHALL be required, unless both `paFiscalCode` and `noticeNumber` are given; in that case the whole retention SHALL be searched.

#### Scenario: Pagination
- **WHEN** 25 payments match and `pageSize=20`
- **THEN** the first page has 20 items and a `nextCursor`, and the second page has 5 items and no cursor

#### Scenario: Invalid cursor
- **WHEN** a malformed cursor is sent
- **THEN** the response is 400 `INVALID_REQUEST`

#### Scenario: Missing window
- **WHEN** `GET /api/payments?psp=A` is called without `from` and `to`
- **THEN** the response is 400 `INVALID_REQUEST`

#### Scenario: Exact key without window
- **WHEN** `GET /api/payments` is called with `paFiscalCode` and `noticeNumber` of a 30-day-old payment and no window
- **THEN** that payment is returned

### Requirement: Attempt list
`GET /api/attempts` SHALL return matching attempts (id, payment key, `paymentToken`, service identifier, PSP, station, channel, start and basis, state, `warning`, `hasAnomaly`, `timelineIncomplete`, revision), sorted by attempt id, with the same pagination and window rule as the payment list.

#### Scenario: Attempts by PSP
- **WHEN** `GET /api/attempts?psp=A` is called with a window
- **THEN** only attempts of PSP `A` active in the window are returned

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

### Requirement: Bounded reads
Aggregates SHALL be computed by the database over the window only (at most 24 hours), and lists SHALL read at most one page plus one row per request. Identical aggregate requests SHALL be served from a cache for at most 5 seconds. Aggregate queries SHALL be bounded in duration and in concurrency, so that dashboard load never prevents ingestion from getting database connections; a query over its time limit SHALL return 503 `QUERY_TIMEOUT`.

#### Scenario: Repeated overview
- **WHEN** two operators request the same overview within 5 seconds
- **THEN** the database computes it once

#### Scenario: Concurrent identical requests
- **WHEN** two identical overview requests arrive at the same instant on the same instance
- **THEN** the database computes it once and both receive the result

#### Scenario: Query too slow
- **WHEN** an aggregate query exceeds its time limit
- **THEN** the query is cancelled in the database and the response is 503 `QUERY_TIMEOUT`

