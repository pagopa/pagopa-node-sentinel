# Spec Delta

## Purpose

Defines the metrics and traces through which operators and the platform observe the health of Nodo Sentinel and of the monitored payment flow, as a base for future alerting.

## ADDED Requirements

### Requirement: Metrics endpoint
The service SHALL expose its metrics in Prometheus format on `/actuator/prometheus`, reachable by the in-cluster scraper and not published on APIM.

#### Scenario: Scrape
- **WHEN** the cluster scraper calls `/actuator/prometheus` on the pod
- **THEN** the response contains the metrics below in Prometheus text format

#### Scenario: Not public
- **WHEN** a client calls the metrics path through APIM
- **THEN** the request is not routed to the service

### Requirement: Low cardinality
Metric tags SHALL have a bounded set of values. Creditor fiscal codes, notice numbers, payment tokens, attempt ids and caller identities SHALL never be metric tags.

#### Scenario: Business identifiers excluded
- **WHEN** the metrics are scraped after ingesting events of many payments
- **THEN** no series carries a PA fiscal code, notice number, payment token or attempt id

### Requirement: Ingestion health metrics
The service SHALL publish, per Event Hubs partition owned by the instance: processing lag (time between enqueue and commit of the last processed event), processed events by outcome (`projected`, `duplicate`, `ignored`, `anomaly`), batch duration, batch retries, and whether the partition is retrying.

#### Scenario: Lag grows when ingestion stops
- **WHEN** events keep arriving on a partition and its batches fail
- **THEN** the lag metric of that partition grows and the retrying indicator is 1

#### Scenario: Duplicates counted
- **WHEN** a redelivered event is skipped by deduplication
- **THEN** the `duplicate` outcome counter increases by one

### Requirement: Pipeline health metrics
The service SHALL publish FSM anomalies by type, the number of unsequenced outbox rows, SSE subscribers by scope, the number of days of premade partitions ahead of the current one, and the duration of each overview section query.

#### Scenario: Partitions running out
- **WHEN** partition maintenance stops running
- **THEN** the premade-days metric decreases day after day, before readiness turns DOWN

#### Scenario: Subscribers tracked
- **WHEN** a client opens and closes an SSE stream on scope `overview`
- **THEN** the subscriber gauge for `overview` goes up by one and back down

### Requirement: Business flow metric
The service SHALL count projected state transitions by entity (`payment`, `attempt`, `recipient`), state and Nodo instance, so that a rise of unresolved states (e.g. `PAYMENT_UNKNOWN`) is visible without opening the console.

#### Scenario: Unresolved state counted
- **WHEN** an attempt of Nodo instance NDP001 transitions to `PAYMENT_UNKNOWN`
- **THEN** the transition counter for entity `attempt`, state `PAYMENT_UNKNOWN`, instance `NDP001` increases by one

### Requirement: Distributed tracing
The service SHALL export traces of HTTP requests, outbound calls and ingestion batches to the configured OpenTelemetry collector, and every log line written within a trace SHALL carry its `trace.id`.

#### Scenario: Request traced
- **WHEN** a request to `/api/overview` is served
- **THEN** a trace with the server span is exported and the request summary log line carries the same `trace.id`

