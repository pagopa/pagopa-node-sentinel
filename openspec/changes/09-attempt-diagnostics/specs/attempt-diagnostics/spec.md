# Spec Delta

## Purpose

Gives operators on-demand diagnostics for a single attempt: a comparison with the state persisted by Nodo Online, and the Registro Eventi events of the attempt with decoded payloads.

## ADDED Requirements

### Requirement: Check DB
`GET /api/attempts/{attemptId}/check-db` SHALL read, from the Nodo Online database of the attempt's service identifier, the logical state (`position_status_snapshot` by PA, NAV) and attempt state (`position_payment_status_snapshot` by PA, NAV, token). It SHALL return observed and database states, the projection revision and the check time, reporting absent snapshots as absent, and SHALL never modify the projection.

#### Scenario: States match
- **WHEN** the projected attempt is `PAID` and Online reports `PAID`
- **THEN** the response shows observed and database attempt state both `PAID`

#### Scenario: Unknown attempt
- **WHEN** the attempt id does not exist
- **THEN** the response is 404 `NOT_FOUND`

### Requirement: Online datasource routing
Each Online database SHALL be bound to its configured service identifier and enabled independently. When the attempt has no service identifier, the response SHALL be 422 `DB_SERVICE_MISSING`. When its service identifier has no enabled database, the response SHALL be 422 `DB_SERVICE_UNCONFIGURED`. On a database error or timeout, the response SHALL be 503 `DB_UNAVAILABLE` with no partial result.

#### Scenario: NDP004 attempt
- **WHEN** an attempt with service identifier `NDP004PROD` is checked
- **THEN** only the NDP004 Online database is queried

#### Scenario: Online down
- **WHEN** the Online database times out
- **THEN** the response is 503 `DB_UNAVAILABLE`

### Requirement: Read-only Online access
Connections to Nodo Online SHALL be read-only sessions, and SHALL never take part in projection transactions.

#### Scenario: Write attempt
- **WHEN** any statement other than a read is issued on an Online connection
- **THEN** the database rejects it

### Requirement: RE consultation request
`POST /api/attempts/{attemptId}/re-events` SHALL accept `{from, to, cursor?, scope?}`, where `from` is inclusive, `to` is exclusive, both are UTC, and `from < to ≤ from + 24h`. `scope` SHALL be `ATTEMPT` (default: PA, NAV and token of the attempt) or `POSITION` (PA and NAV only). Correlation keys SHALL come only from the projection, never from the client. Query parameters and unknown scopes SHALL be rejected with 400 `RE_INVALID_REQUEST`.

#### Scenario: Window too wide
- **WHEN** `to - from` is 25 hours
- **THEN** the response is 400 `RE_INVALID_REQUEST`

### Requirement: RE consultation response
The response SHALL contain the attempt id, the effective window, a coverage indicator, up to 100 events per page ordered by insertion time, a `truncated` flag, warnings and an opaque `cursor` for the next page. Each event SHALL expose its RE fields and the payload decoded from Base64 as text, with a decode status. A payload that cannot be decoded, or that is too large, SHALL be omitted with a reason. A consultation SHALL return at most 1000 events across its pages.

#### Scenario: Decoded payload
- **WHEN** an event carries a Base64 SOAP request
- **THEN** the response shows its decoded XML text with status `DECODED`

### Requirement: RE window clipping and cursor
The window SHALL be clipped to the source retention (default 90 days). A cursor SHALL be valid for 5 minutes from the first page, and only for the same attempt, window and scope. An expired or foreign cursor SHALL return 410 `CURSOR_EXPIRED`.

#### Scenario: Expired cursor
- **WHEN** a cursor older than 5 minutes is used
- **THEN** the response is 410 `CURSOR_EXPIRED`

### Requirement: RE protection limits
The service SHALL allow at most 4 concurrent RE reads and 60 reads per minute. Excess requests SHALL fail immediately with 429. Each query SHALL be bounded by a timeout (default 60 s); a timeout SHALL return 504. A source error SHALL return 502 `RE_SOURCE_ERROR`.

#### Scenario: Too many concurrent reads
- **WHEN** a fifth RE consultation starts while four are running
- **THEN** it fails with 429

### Requirement: RE consultation gated
RE consultation SHALL be disabled by default. While disabled, the endpoint SHALL return 503 `RE_UNAVAILABLE` and SHALL NOT contact Data Explorer. RE parameters and payloads SHALL never be written to logs or telemetry.

#### Scenario: Disabled
- **WHEN** RE consultation is disabled and the endpoint is called
- **THEN** the response is 503 `RE_UNAVAILABLE`


