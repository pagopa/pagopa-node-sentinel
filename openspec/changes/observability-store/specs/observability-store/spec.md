# Spec Delta

## Purpose

Defines the PostgreSQL store of Nodo Sentinel: the functional projection of payments, attempts and receipt recipients, the ingestion metadata, their schema migrations and the GDPR data retention.

## ADDED Requirements

### Requirement: Dedicated observability schema
The service SHALL persist all its data in the PostgreSQL schema `observability`, storing every timestamp in UTC. Connection URL, username and password SHALL be provided by configuration; the password SHALL come from a secret.

#### Scenario: Startup with valid configuration
- **WHEN** the service starts with a reachable database
- **THEN** it connects to schema `observability` and `/actuator/health/readiness` returns `UP`

#### Scenario: Database unreachable
- **WHEN** the database is not reachable
- **THEN** `/actuator/health/readiness` returns `DOWN` with HTTP 503

### Requirement: Versioned schema migrations
The schema SHALL be created and evolved only by versioned migrations, starting from a new baseline independent of the legacy changesets, applied by a dedicated manually triggered pipeline on exactly one selected environment (dev, uat or prod). The service itself SHALL NOT alter the schema.

#### Scenario: Migration on an empty schema
- **WHEN** the migration pipeline runs for `dev` on an empty `observability` schema
- **THEN** all baseline tables exist and the migration history records the baseline

#### Scenario: Already migrated schema
- **WHEN** the migration pipeline runs again on an up-to-date schema
- **THEN** no migration is re-applied and existing data is untouched

#### Scenario: Unsupported environment
- **WHEN** the migration pipeline is triggered with an environment other than dev, uat or prod
- **THEN** it fails before connecting to any database

#### Scenario: Service started before migration
- **WHEN** the service starts on a schema missing the baseline tables
- **THEN** startup fails and the schema is not modified

### Requirement: Functional projection model
The store SHALL hold one logical payment per (`pa_fiscal_code`, `notice_number`), any number of attempts unique by `attempt_id` and receipt recipients unique by `recipient_id`, each with an ordered list of state transitions carrying state, optional time, timestamp basis and optional application trigger.

#### Scenario: Payment uniqueness
- **WHEN** a second payment with the same `pa_fiscal_code` and `notice_number` is stored
- **THEN** the store rejects it

#### Scenario: Transition order
- **WHEN** the transitions of an entity are read
- **THEN** they are returned in the order they were appended

#### Scenario: Cascade on removal
- **WHEN** a payment is removed
- **THEN** its attempts, recipients and all their transitions are removed

### Requirement: Data minimisation
The store SHALL persist only technical identifiers and states (creditor fiscal code, notice number, payment token, PSP, station, channel, service identifier, timestamps). It SHALL NOT persist payloads, receipts, amounts or debtor data.

#### Scenario: Schema inspection
- **WHEN** the baseline schema is inspected
- **THEN** no column holds payloads, receipts, amounts or debtor data

### Requirement: Ingestion metadata
The store SHALL keep an ingestion inbox keyed by event unique id, with event source position, outcome, processing time and expiry, and an anomaly log with type, optional correlation keys (including payment token), detail and record time.

#### Scenario: Duplicate inbox key
- **WHEN** an inbox entry with an existing unique id is inserted
- **THEN** the store rejects it

### Requirement: Projection retention
The service SHALL remove, at least hourly, attempts 60 days after `attempt_started_at` (or after first observation when the start is unknown), recipients 60 days after first observation, and payments left without attempts and recipients 60 days after first observation.

#### Scenario: Expired attempt
- **WHEN** retention runs and an attempt started more than 60 days ago
- **THEN** the attempt and its transitions are removed

#### Scenario: Payment with remaining attempts
- **WHEN** retention removes one attempt of a payment that still has a non-expired attempt
- **THEN** the payment is kept

#### Scenario: Recent payment without attempts
- **WHEN** retention runs and a payment first observed 1 hour ago has no attempts and no recipients
- **THEN** the payment is kept

#### Scenario: Old payment without attempts
- **WHEN** retention runs and a payment first observed more than 60 days ago has no attempts and no recipients
- **THEN** the payment and its transitions are removed

### Requirement: Metadata retention
The service SHALL remove inbox entries past their expiry and anomalies older than 60 days. Inbox entries of projected events SHALL expire after 60 days; inbox entries of primitive request/response events SHALL expire after 1 day.

#### Scenario: Primitive inbox entry
- **WHEN** retention runs and a primitive inbox entry was processed more than 1 day ago
- **THEN** the entry is removed

#### Scenario: Projected inbox entry
- **WHEN** retention runs and a projected-event inbox entry was processed 2 days ago
- **THEN** the entry is kept

### Requirement: Non-blocking retention
Retention SHALL delete in bounded batches, each committed separately, so that ingestion is never blocked for the whole run. A failed run SHALL be logged and retried at the next schedule without stopping the service.

#### Scenario: Large backlog
- **WHEN** retention finds more expired rows than one batch
- **THEN** it removes them in consecutive committed batches until none remain

#### Scenario: Failure during a run
- **WHEN** a retention batch fails
- **THEN** the error is logged, committed batches stay removed and the next run resumes

