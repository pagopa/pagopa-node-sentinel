# Proposal

## Why

Nodo Sentinel re-engineers the `observability` service of `pagopa-node-technical-support-worker` (Quarkus, Java 17) following the Nodo Sentinel Design Review (DR), with these agreed deviations: the service is a real-time monitor (windows up to 24 hours, no pre-aggregated data), it scales horizontally, and it uses only native PostgreSQL 16 features plus `pg_partman`/`pg_cron`. Every following slice persists into the same PostgreSQL schema, so the store, its migrations, its partitioning and its 60-day retention must exist first. At the target volumes (~4M attempts and ~20M transitions per day) row-by-row retention on the largest tables is not viable; the legacy schema also grew through 12 incremental migrations with redundant indexes and inconsistent column sizes.

## What Changes

- Connect the service to the PostgreSQL `observability` schema (same schema name as legacy, data restarted from zero).
- Replace the template H2 dependency with PostgreSQL + Liquibase, with a new baseline changeset. Migrations run in a dedicated, manually triggered GitHub Action per environment; the service only validates the schema.
- Create the projection tables (`payment`, `attempt`, `recipient` and their `*_transition` tables) and the ingestion metadata tables (`ingestion_inbox`, `ingestion_anomaly`) with the fixes listed in design.md.
- **NEW:** transition tables and inbox are partitioned by day and managed by `pg_partman`, scheduled by `pg_cron`; retention drops whole partitions.
- Row retention job for attempts, recipients, payments and anomalies (60 days), run by one instance at a time; inbox kept 7 days (redelivery protection only).
- Expose the DB and the partition availability in the readiness probe.
- Tables owned by later slices are **not** created here; each slice adds its own changeset.
- Liquibase contains only tables, indexes and partition registrations; schema, role, grants, extensions and the `pg_cron` job are provided by the platform pipeline `nodo-aux-db-schema-pipelines.yml` (organization convention).
- **BREAKING** (deployment): new database; the platform pipeline must run before the first migration; the legacy service must be stopped first.

## Capabilities

### New Capabilities
- `observability-store`: PostgreSQL schema of the functional projection and ingestion metadata, its migrations, partitioning and data retention.

### Modified Capabilities
- None.

## Impact

- `pom.xml`: remove `h2`; add `spring-boot-starter-data-jpa`, `postgresql`, `liquibase-maven-plugin`; test only: `spring-boot-starter-liquibase` (tests apply the migrations), Testcontainers PostgreSQL (image with `pg_partman`).
- New workflow `.github/workflows/db_migration.yml` (GitHub Environment secrets `OBSERVABILITY_DATASOURCE_*`).
- Platform pipeline `nodo-aux-db-schema-pipelines.yml` (outside this repository): `pg_partman` extension and grants, `pg_cron` maintenance job. Server prerequisites: `pg_partman`, `pg_cron` in `azure.extensions`.
- `src/main/resources`: datasource/Liquibase properties, `db/changelog/` baseline.
- New JPA entities, retention job, readiness indicators.
- Helm values (dev/uat/prod): datasource URL/username env and password secret.

