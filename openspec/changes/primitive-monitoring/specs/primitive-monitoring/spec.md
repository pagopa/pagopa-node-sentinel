# Spec Delta

## Purpose

Counts the SOAP/REST primitive calls seen on the Registro Eventi and detects calls answered late or not at all, so operators can spot slow or unreachable counterparts.

## ADDED Requirements

### Requirement: Primitive event admission
An RE event SHALL be counted as a primitive leg when `categoriaEvento` is `INTERFACCIA`, `sottoTipoEvento` is `REQ` or `RESP`, and both `sessionId` and `tipoEvento` are non-blank and at most 128 characters. Other interface events SHALL be dropped. Primitive events SHALL never change the payment projection.

#### Scenario: Request leg
- **WHEN** an `INTERFACCIA` event with `sottoTipoEvento` `REQ`, a `sessionId` and `tipoEvento` `activatePaymentNoticeV2` arrives
- **THEN** one request is counted for `activatePaymentNoticeV2`

#### Scenario: Missing session
- **WHEN** an interface `REQ` event has no `sessionId`
- **THEN** it is not counted

### Requirement: Primitive deduplication
Primitive events SHALL be deduplicated through the ingestion inbox like projected events, with entries expiring after 1 day. A second leg of the same kind for the same (`sessionId`, `tipoEvento`) SHALL be ignored.

#### Scenario: Duplicate request
- **WHEN** two `REQ` events with different `uniqueId` but the same `sessionId` and `tipoEvento` arrive
- **THEN** only one request is counted

### Requirement: Missing event time
A primitive event without a usable `dataOraEvento` SHALL NOT be counted and SHALL be recorded as anomaly `MISSING_EVENT_TIME`.

#### Scenario: No time
- **WHEN** a primitive `REQ` has no `dataOraEvento`
- **THEN** a `MISSING_EVENT_TIME` anomaly is recorded and no counter changes

### Requirement: Call direction
The direction of a call SHALL be `INBOUND` when `erogatore` is `NodoDeiPagamentiSPC`, `OUTBOUND` when `fruitore` is `NodoDeiPagamentiSPC`, and `UNKNOWN` otherwise (case-insensitive, trimmed). When the request leg is available, its direction and dimensions SHALL take precedence over those of the response.

#### Scenario: Nodo calls a PSP
- **WHEN** a `REQ` has `fruitore` `NodoDeiPagamentiSPC` and `erogatore` a PSP
- **THEN** the call is counted as `OUTBOUND`

### Requirement: Per-minute counters
Counters SHALL be kept per UTC minute of the request time and per (service identifier, primitive = `tipoEvento`, direction, PSP, channel, station), with `requests`, `responses` and `warnings`. A missing dimension SHALL be stored as the empty value. A response SHALL be counted only once both legs are known, in the minute of the request, whatever the arrival order of the legs.

#### Scenario: Response before request
- **WHEN** the `RESP` of a call arrives before its `REQ`
- **THEN** after both arrive, one request and one response are counted in the minute of the request

### Requirement: Response-time warning
A call SHALL be counted as warning exactly once when its response arrives more than 10 s after its request, or when no response has arrived 10 s after the request. A request ingested late SHALL get the full 10 s from its ingestion time before being flagged as unanswered. Unanswered calls SHALL be checked at least every 2 s.

#### Scenario: Slow response
- **WHEN** a response arrives 12 s after its request
- **THEN** the call is counted as one response and one warning

#### Scenario: No response
- **WHEN** no response arrives within 10 s of the request
- **THEN** the call is counted as one warning within the next check

#### Scenario: Response after warning
- **WHEN** a response arrives after the call was already flagged as unanswered
- **THEN** the response is counted and the warning is not counted again

### Requirement: Warning detail
For each warning, the service SHALL keep the request time, service identifier, primitive, PSP, channel, creditor fiscal code and station.

#### Scenario: Warning recorded
- **WHEN** a call is flagged as warning
- **THEN** a warning detail with the request attributes exists

### Requirement: Warning list endpoint
`GET /api/overview/primitive-warnings` SHALL return the warning details of one `primitive` (required) in the window [`from`, `to`) (default last hour, at most 60 days, optional `live`), filtered by `serviceIdentifier`, `psp`, `canale` and `stazione`. Results SHALL be sorted newest first and paginated with `pageSize` (default 20, max 100) and an opaque `cursor`. List and counters SHALL use the same window and filters.

#### Scenario: List matches counter
- **WHEN** the overview reports 3 warnings for `sendPaymentOutcome` in a window
- **THEN** the warning list for the same primitive and window has 3 items

#### Scenario: Missing primitive
- **WHEN** the endpoint is called without `primitive`
- **THEN** it returns 400 `INVALID_REQUEST`

### Requirement: Primitive data retention
Counters and warning details SHALL be removed 60 days after their minute or request time. Transient call rows SHALL be removed 5 minutes after creation, once any overdue warning has been recorded.

#### Scenario: Old counters
- **WHEN** retention runs and a counter minute is older than 60 days
- **THEN** the counter is removed

