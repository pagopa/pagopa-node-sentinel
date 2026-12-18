# Design

## Context

- See proposal.md for motivation. Requirements are in `specs/observability-store/spec.md`.
- Legacy reference: `pagopa-node-technical-support-worker`:
  - `src/main/resources/db/observability/changes/0001..0012`;
  - `ProjectionRepository#sweepExpired`, `RetentionCleaner`, `IngestionProjectionWriter`;
  - `.github/workflows/05_db_migration_with_github_runner.yml`.
- The current project is a Spring Boot 4 / Java 25 skeleton without persistence: `01-platform-hardening` removed H2 and `spring-boot-starter-data-jpa`, which this change reintroduces with PostgreSQL.
- Target: PostgreSQL 16.15 (new database). Volumes: ~4M attempts/day, ~20M state transitions/day, 60-day retention.
- The service scales horizontally (the DR phase-1 single pod is a limit to overcome): every scheduled job that must run once is guarded by a PostgreSQL advisory lock.

## Goals / Non-Goals

**Goals:**

- A clean baseline schema aligned with the DR data layer, with legacy fixes applied.
- Retention without large `DELETE`s on the biggest tables: daily partitions dropped as a whole.

**Non-Goals:**

- Tables owned by later slices: `ingestion_partition` (re-ingestion), `primitive_*` (primitive-monitoring), `outbox_event`, `projection_meta` (live-updates), `audit_record` (audit).
- Writing the projection (re-ingestion slice) or reading it (query API slice).

## Decisions

### D1 – Liquibase in a dedicated GitHub Action

`.github/workflows/db_migration.yml` is a port of the legacy workflow:
- trigger: `workflow_dispatch` with a choice input (`dev`, `uat`, `prod`);
- a validation job checks the input first; only then does a job start on the self-hosted runner of that environment, bound to its GitHub Environment (approval protections apply);
- the migration job sets up JDK 25 and runs `mvn -B process-resources liquibase:update`, with credentials from the Environment secrets `OBSERVABILITY_DATASOURCE_URL/USERNAME/PASSWORD`;
- the `liquibase-maven-plugin` is configured in `pom.xml` with `defaultSchemaName=observability`;
- it connects as the `observability` role, owner of the schema.

**Scope of Liquibase (organization convention):** the changelog contains only tables, indexes and the partition registration of its own tables (`partman.create_parent`, `partman.part_config`). Schema, roles, grants, extensions and the `pg_cron` job are owned by the platform pipeline `nodo-aux-db-schema-pipelines.yml` (Azure DevOps), which runs as the server administrator before the first migration.

The service runs with `ddl-auto=validate` and has no Liquibase on its runtime classpath: `spring-boot-starter-liquibase` is a test dependency only, so the service cannot migrate by construction. A missing migration makes startup fail and never changes the schema. Tests run the real changelog through the Liquibase auto-configuration.

The master changelog declares a precondition (`onFail: HALT`) that `pg_partman` is installed: without the platform pipeline the migration stops before any changeset, so no table is left created but unregistered.

- **Alternative rejected:** Liquibase at startup. It needs DDL rights on the app role and makes migrations implicit.

### D2 – One changeset file per slice

- Layout: `db/changelog/db.changelog-master.yaml` includes `changes/0001-observability-store.sql` (Liquibase formatted SQL).
- Each later slice appends its own file.

### D3 – Baseline schema vs legacy / DR

| Element | Legacy | New | Why |
|---|---|---|---|
| `idx_payment_key` | present | **dropped** | Duplicates `uk_payment_key` |
| `payment.first_seen_at` | absent | **added** (NOT NULL) | Fixes a legacy bug: payments without attempts or recipients were deleted at the next hourly sweep. **DR to be updated.** |
| `position` on attempt, recipient and transitions | JPA `@OrderColumn` | **dropped** | Ordering by identity `id` is enough (D3.1). **DR to be updated.** |
| Transition tables | plain, FK `ON DELETE CASCADE` | **partitioned by day on `recorded_at`**, no FK (D4) | Retention by partition drop |
| `recorded_at` on transitions | absent | **added** (NOT NULL, ingestion time) | Partition key, never null, never updated |
| `ingestion_inbox` | plain, `expires_at` per row | **partitioned by day on `enqueued_at`** (D5) | Retention by partition drop |
| `recipient.expires_at` | nullable | NOT NULL (`first_seen_at + 60d`) | Deterministic retention |
| `ingestion_inbox.event_hub` | 128, then altered to 512 | 512 | Folds the legacy change into the baseline |
| `ingestion_anomaly.payment_token` | always `null` | populated | The token is visible to all operators |
| Ids | JPA defaults | one `SEQUENCE` per table, `INCREMENT BY 50` | Matches `allocationSize = 50`; `IDENTITY` disables Hibernate insert batching |
| `current_state` indexes on `payment`, `attempt`, `recipient` | present | **dropped** | `current_state` changes ~15 times per attempt: an index on it prevents HOT updates and multiplies write I/O. State filters run on the rows already selected by the window or the key; re-added as a composite index only if the `05` performance test needs it |
| `fillfactor` | default (100) | 80 on `payment`, `attempt`, `recipient` | Free space in each page keeps in-place (HOT) updates of state and flags possible |
| Timestamp columns | `timestamp(6)` | `timestamptz` | Hibernate maps `Instant` to `timestamptz`; values are absolute instants, daily partition bounds are UTC days (server time zone UTC) |
| `idx_payment_first_seen` | absent | **added** on `payment (first_seen_at)` | Retention of payments without children (D8) without a full scan; set once, so it does not block HOT updates |

Unchanged from the legacy schema:
- column sizes: PA 11, NAV 18, token 128, ids 64, state 32, trigger 512;
- `payment` → `attempt` / `recipient` foreign keys with `ON DELETE CASCADE`;
- the indexes on psp, canale, stazione (set once, so they do not block HOT updates), token, `expires_at`, `attempt_started_at`, the anomaly key and time.

New indexes: `(transition_at, <owner id>)` on each transition table, used by the window queries (index-only "active in window" lookups).

### D3.1 – Why `position` is not needed despite Event Hubs ordering

Event Hubs guarantees order only within a partition, so events of the same payment may arrive late or out of order. The legacy service never inserts a transition in the middle of a timeline (`IngestionProjectionWriter` only does `timeline.add(...)` and in-place updates):
- **Order comes from the FSM, not from arrival or timestamps** (DR, Reliability). An "early" state is appended, and its unique predecessors are appended before it as `INFERRED`.
- **A late predecessor never creates a new row.** It is either rejected as a regression, or it corrects the already-inferred row in place (real `transition_at`, basis `SOURCE_EVENT`, trigger).
- **Several possible paths:** only the event state is appended and the entity is flagged `timeline_incomplete`.

Appends for one entity are serialized by the per-payment row lock held by the re-ingestion slice, so the identity `id` is monotonic per entity and `ORDER BY id` gives the legacy order.

**Constraint for later slices:** if a rule must insert a transition between existing ones, reintroduce `position` with its own changeset.

### D4 – Partitioned transitions

- `payment_transition`, `attempt_transition`, `recipient_transition` are `PARTITION BY RANGE (recorded_at)`, one partition per UTC day. Primary key `(id, recorded_at)`.
- **Why `recorded_at` and not `transition_at`:** `transition_at` is null for basis `ANOMALY` and is corrected in place by late events; a partition key must be non-null and should never move rows across partitions.
- **No foreign key to the owner:** a cascade would turn every owner delete into row deletes on the partitioned tables, which is what partitioning avoids. Owners are deleted in batches; their transitions disappear when their partition is dropped. Readers always join the owner, so orphan transitions are never returned.
- Window queries add `recorded_at >= :from - :skew` (default 10 min) to prune partitions: a transition is never recorded before it happened, minus clock skew.

### D5 – Partitioned inbox

- `ingestion_inbox` is `PARTITION BY RANGE (enqueued_at)` (Event Hubs enqueued time), unique key `(enqueued_at, dedup_key)`.
- A redelivered event keeps its enqueued time, so it hits the same partition and the same unique key: deduplication still works.
- The inbox only protects against redelivery, so it is kept 7 days (at least the Event Hubs retention) for every event kind. The value is the `pg_partman` retention set by the changeset; changing it needs a new changeset. The legacy per-row expiry (60 days / 1 day) is dropped.

### D6 – Partition management with `pg_partman` and `pg_cron`

- The baseline registers the three transition tables and the inbox with `partman.create_parent` (daily, `p_premake` 7, no default partition: a row without partition fails instead of filling a default partition that would block maintenance) and sets `retention` (transitions: 61 days; inbox: 7 days) with `retention_keep_table = false`.
- The platform pipeline (not this repository) provides:
  - `pg_partman` in schema `partman` of database `nodo-aux`, with the grants recommended by Azure for the role that runs `pg_partman` (`ALL` on schema and tables of `partman`, `EXECUTE` on its functions and procedures, `TEMPORARY` on the database). That role is `observability` itself: it owns the schema and every partition set (tables created by Liquibase as `observability`), which is the only ownership requirement of `pg_partman`. A separate `partman_role` is not used because it would need ownership of the application tables;
  - the `pg_cron` job `observability-partman-maintenance`, hourly, registered with `cron.schedule_in_database` (the extension lives in `cron.database_name`, `postgres` on Azure). It runs as `observability` (`SET ROLE`) and calls `partman.run_maintenance(parent_table)` only for the `observability.%` entries of `partman.part_config`, so tables added by later slices are maintained without touching the job, and partition sets of other schemas in the shared database are left alone.
- **Prerequisites on the server:** `pg_partman` and `pg_cron` allowed in `azure.extensions`, `pg_cron` in `shared_preload_libraries` (infrastructure).
- **UTC days:** `pg_partman` computes partition bounds in the session time zone (pgjdbc uses the JVM one). The changesets run `SET LOCAL TIME ZONE 'UTC'` before `create_parent`, the `pg_cron` job runs with the server time zone (UTC on Azure) and the test JVMs run with `-Duser.timezone=UTC`, so every partition is a UTC day whatever the runner time zone.
- A `HealthIndicator` (`partitions`) reports `DOWN` when the last partition of any `observability.%` partition set ends before now + 2 days (an insert without partition would block ingestion). The readiness group is `readinessState`, `db` (Spring Boot `DataSourceHealthIndicator`) and `partitions`; liveness does not depend on the database.
- **Alternative rejected:** own PL/pgSQL function scheduled by the app. Possible, but `pg_partman` is standard and the database is new.

### D7 – JPA with Spring Data

- Entities: `Payment`, `Attempt`, `Recipient`, and one transition entity per type.
- Transitions are mapped as `@OneToMany(fetch = LAZY)` with `@OrderBy("id")`, without cascade remove; use cases load them with fetch joins.
- Ids: `@SequenceGenerator(allocationSize = 50)` on the table sequence.
- Settings: `ddl-auto=validate`, `open-in-view=false`, `hibernate.jdbc.batch_size=200`, `order_inserts=true`, `order_updates=true`; JDBC URL with `reWriteBatchedInserts=true` (batches become multi-row inserts).
- SQL that JPQL cannot express (upserts, `FOR UPDATE` in key order, aggregations, batched deletes) is written as native `@Query` methods returning records or projections.

### D8 – Retention job

- Triggered by `@Scheduled(cron = "${sentinel.retention.cron:0 0 * * * *}")`.
- Native batched deletes, one transaction per batch, in this order: attempts, recipients, payments without children, anomalies. Transitions and inbox are handled by partition drop (D6).
- Each batch transaction first takes `pg_try_advisory_xact_lock(<retention>)`; if another instance holds it, this instance ends its run. The lock is released by commit or rollback, so a failure can never leave it held by a pooled connection. Two instances may alternate between batches: harmless, each batch deletes only rows already expired.
- **Alternative rejected:** session-level `pg_try_advisory_lock` held for the whole run. If the unlock is skipped (exception, timeout), the lock stays on a connection returned to the Hikari pool and the job never runs again on any instance.

### D9 – Tests on real PostgreSQL

- Testcontainers PostgreSQL on an image `postgres:16` plus `postgresql-16-partman` (Dockerfile under `src/test/resources`), one container per JVM shared by every Spring context; H2 is removed.
- A test init script reproduces the platform pipeline (role, schema, `pg_partman`, grants) so that the changelog runs with the same rights as in the environments. Because the container user is a superuser, the tests expose a `JdbcConnectionDetails` bean that connects as `observability` instead of `@ServiceConnection` (which would use the container superuser).
- Partition maintenance is invoked directly in tests; `pg_cron` is not used.

### D10 – Configuration

- Environment variables: `OBSERVABILITY_DATASOURCE_URL`, `OBSERVABILITY_DATASOURCE_USERNAME`, `OBSERVABILITY_DATASOURCE_PASSWORD` (secret), `OBSERVABILITY_DATASOURCE_MAX_SIZE` (default 10).
- `sentinel.retention.days=60`, `sentinel.retention.batch-size=5000`, `sentinel.retention.cron=0 0 * * * *`.
- Inbox retention is fixed by the changeset (D5); the transition skew of D4 is configured by its first reader, the query API (`05`).
- The Docker AOT training run has no database: it passes placeholder datasource values, `ddl-auto=none` and `hibernate.boot.allow_jdbc_metadata_access=false`, so the context refreshes without connecting.

## Risks / Trade-offs

- [Restart from zero loses history] → Accepted by the user.
- [Deploy before migration] → Startup fails on schema validation; run the DB migration workflow before every release that adds a changeset.
- [Platform pipeline not run] → The migration fails on `partman.create_parent` before the service is deployed; the prerequisite is documented in the README and in the migration plan.
- [Shared `partman` extension in `nodo-aux`] → Upgrades are coordinated by the platform team; the pipeline re-applies the grants after an upgrade.
- [Maintenance job not running] → Readiness DOWN two days before the last premade partition is used.
- [Orphan transitions until their partition is dropped] → Never read (owner join); bounded to one day of retention margin.
- [`mvn verify` needs Docker] → Documented in the README.

## Migration Plan

1. Allow `pg_partman` and `pg_cron` on the server (`azure.extensions`), then run the platform pipeline `nodo-aux-db-schema-pipelines.yml` for the environment (role, schema, `pg_partman`, grants, maintenance job).
2. Scale the legacy `nodo-observability` deployment to 0, so its Event Hubs consumer stops.
3. Run the `DB migration` workflow for the environment; it creates the baseline tables and registers their partition sets.
4. Deploy Nodo Sentinel.
5. **Rollback:** scale Nodo Sentinel to 0 and redeploy legacy on its own schema copy; its consumer resumes from its own checkpoint container.

