# Spec Delta

## Purpose

Shows operators the scheduled maintenances of creditor stations and the configuration cache versions loaded by each Nodo instance, so configuration-related incidents can be recognised quickly.

## ADDED Requirements

### Requirement: Scheduled maintenances
`GET /api/apiconfig/maintenances` SHALL return the station maintenances starting in [now, now + window] (default 7 days). Each item SHALL have broker code and name, start and end time, stations and creditor institutions (code, business name). The response SHALL also carry fetch time, window bounds and the `stale` flag. Query parameters SHALL be rejected with 400.

#### Scenario: Maintenances listed
- **WHEN** API-Config reports a maintenance starting tomorrow
- **THEN** it appears in the response with its stations and creditors

### Requirement: Maintenance cache
Maintenances SHALL be loaded at startup, refreshed daily at midnight Europe/Rome, and loaded on first request if no load has ever succeeded. A failed refresh SHALL keep the previous data and set `stale` to true until the next successful refresh. If no load has ever succeeded, the endpoint SHALL return 503 `MAINTENANCE_UNAVAILABLE`.

#### Scenario: API-Config down after a good load
- **WHEN** the nightly refresh fails
- **THEN** the endpoint returns the previous maintenances with `stale` true

#### Scenario: API-Config never reachable
- **WHEN** no load has ever succeeded
- **THEN** the endpoint returns 503 `MAINTENANCE_UNAVAILABLE`

### Requirement: Nodo cache versions
`GET /api/nodo-monitoring/cache/version` SHALL query in parallel the cache version of every configured Nodo instance (NDP001, NDP004) and of API-Config cache. It SHALL return, per node, name, target, outcome, DB status, cache id, version, environment and service identifier, and for API-Config cache its id, version and timestamp. The response SHALL carry the check time.

#### Scenario: All sources answer
- **WHEN** both nodes and API-Config cache answer
- **THEN** every entry has outcome `OK` and its version

### Requirement: Partial failures
Each source SHALL be bounded by a timeout (default 6 s). A source without a subscription key SHALL report `UNCONFIGURED` without being called. A failing or timed-out source SHALL report `UNAVAILABLE`. The endpoint SHALL still answer 200 with the other sources.

#### Scenario: One node down
- **WHEN** NDP004 does not answer within the timeout
- **THEN** NDP004 reports `UNAVAILABLE`, NDP001 reports its version, and the status is 200

### Requirement: Secret handling
Subscription keys SHALL come from secrets and SHALL never appear in logs or responses.

#### Scenario: Error logging
- **WHEN** a call to an external source fails
- **THEN** the log names the source and the error class but no key

