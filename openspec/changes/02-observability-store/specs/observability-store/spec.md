# Spec Delta

## Purpose

Defines the PostgreSQL store of Nodo Sentinel: the functional projection of payments, attempts and receipt recipients, the ingestion metadata, their schema migrations, partitioning and the GDPR data retention.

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

### Requirement: Migration scope
Migrations SHALL contain only tables, indexes and the partition registration of those tables. The schema, roles, grants, extensions and scheduled database jobs SHALL be provisioned by the platform database pipeline, outside the service repository.

#### Scenario: Migration content
- **WHEN** the baseline changeset is inspected
- **THEN** it contains no `CREATE SCHEMA`, `CREATE ROLE`, `GRANT`, `CREATE EXTENSION` or `pg_cron` statement

#### Scenario: Platform prerequisites missing
- **WHEN** the migration pipeline runs on a database where the platform pipeline has not installed `pg_partman`
- **THEN** the migration fails and no baseline table is left partially registered

### Requirement: Functional projection model
The store SHALL hold one logical payment per (`pa_fiscal_code`, `notice_number`), any number of attempts unique by `attempt_id` and receipt recipients unique by `recipient_id`, each with an ordered list of state transitions carrying state, optional time, timestamp basis, optional application trigger and record time.

#### Scenario: Payment uniqueness
- **WHEN** a second payment with the same `pa_fiscal_code` and `notice_number` is stored
- **THEN** the store rejects it

#### Scenario: Transition order
- **WHEN** the transitions of an entity are read
- **THEN** they are returned in the order they were appended

#### Scenario: Removed owner
- **WHEN** a payment is removed
- **THEN** its attempts and recipients are removed and none of its transitions is returned by any read

### Requirement: Data minimisation
The store SHALL persist only technical identifiers and states (creditor fiscal code, notice number, payment token, PSP, station, channel, service identifier, timestamps). It SHALL NOT persist payloads, receipts, amounts or debtor data.

#### Scenario: Schema inspection
- **WHEN** the baseline schema is inspected
- **THEN** no column holds payloads, receipts, amounts or debtor data

### Requirement: Ingestion metadata
The store SHALL keep an ingestion inbox keyed by Event Hubs enqueued time and event deduplication key, with event source position, outcome and processing time, and an anomaly log with type, optional correlation keys (including payment token), detail and record time.

#### Scenario: Duplicate inbox key
- **WHEN** an inbox entry with an existing enqueued time and deduplication key is inserted
- **THEN** the store rejects it

### Requirement: Daily partitions
Transition tables SHALL be partitioned by day on their record time and the inbox by day on the enqueued time. Partitions SHALL be created at least 7 days ahead by a scheduled database job. When the partitions of the next 2 days are missing, readiness SHALL report `DOWN`.

#### Scenario: Partitions ahead
- **WHEN** partition maintenance has run
- **THEN** partitions exist for each of the next 7 days

#### Scenario: Missing partitions
- **WHEN** no partition exists for tomorrow
- **THEN** `/actuator/health/readiness` returns `DOWN`

### Requirement: Projection retention
The service SHALL remove, at least hourly, attempts 60 days after `attempt_started_at` (or after first observation when the start is unknown), recipients 60 days after first observation, and payments left without attempts and recipients 60 days after first observation. Transition partitions SHALL be dropped 61 days after their day.

#### Scenario: Expired attempt
- **WHEN** retention runs and an attempt started more than 60 days ago
- **THEN** the attempt is removed

#### Scenario: Payment with remaining attempts
- **WHEN** retention removes one attempt of a payment that still has a non-expired attempt
- **THEN** the payment is kept

#### Scenario: Recent payment without attempts
- **WHEN** retention runs and a payment first observed 1 hour ago has no attempts and no recipients
- **THEN** the payment is kept

#### Scenario: Old payment without attempts
- **WHEN** retention runs and a payment first observed more than 60 days ago has no attempts and no recipients
- **THEN** the payment is removed

#### Scenario: Old transition partition
- **WHEN** partition maintenance runs and a transition partition is 62 days old
- **THEN** the partition is dropped

### Requirement: Metadata retention
Inbox partitions SHALL be dropped after the configured inbox retention (default 7 days, at least the Event Hubs retention). Anomalies SHALL be removed 60 days after their record time.

#### Scenario: Old inbox partition
- **WHEN** partition maintenance runs and an inbox partition is 8 days old
- **THEN** the partition is dropped

#### Scenario: Recent inbox entry
- **WHEN** partition maintenance runs and an inbox entry was enqueued 2 days ago
- **THEN** the entry is kept

### Requirement: Non-blocking retention
Row retention SHALL delete in bounded batches, each committed separately, and SHALL run on one instance at a time. A failed run SHALL be logged and retried at the next schedule without stopping the service.

#### Scenario: Large backlog
- **WHEN** retention finds more expired rows than one batch
- **THEN** it removes them in consecutive committed batches until none remain

#### Scenario: Failure during a run
- **WHEN** a retention batch fails
- **THEN** the error is logged, committed batches stay removed and the next run resumes

#### Scenario: Two instances
- **WHEN** two instances start the retention job at the same time
- **THEN** only one of them deletes rows

