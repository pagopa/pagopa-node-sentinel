# Proposal

## Why

Nodo Sentinel re-engineers the `observability` service of `pagopa-node-technical-support-worker` (Quarkus, Java 17) following the Nodo Sentinel Design Review (DR). Every following slice (RE ingestion, primitives, query API, SSE) persists into the same PostgreSQL schema, so the store, its migrations and its 60-day retention must exist first. The legacy schema grew through 12 incremental migrations with redundant indexes and inconsistent column sizes; the new service restarts from zero with a clean baseline.

## What Changes

- Connect the service to the PostgreSQL `observability` schema (same schema name as legacy, data restarted from zero).
- Replace the template H2 dependency with PostgreSQL + Liquibase, with a new baseline changeset (legacy changesets `0001`–`0012` are not carried over). Migrations run in a dedicated, manually triggered GitHub Action per environment, as in the legacy service; the service only validates the schema.
- Create the functional projection tables (`payment`, `attempt`, `recipient` and their `*_transition` tables) and the ingestion metadata tables (`ingestion_inbox`, `ingestion_anomaly`) as defined by the DR data layer, with the fixes listed in design.md.
- Add a scheduled retention job: 60 days for projection, projected-event inbox and anomalies; 1 day for primitive (REQ/RESP) inbox entries.
- Expose the DB in the readiness probe.
- Tables owned by later slices (`primitive_*`, `outbox_event`, `projection_meta`, `audit_record`) are **not** created here; each slice adds its own changeset.
- **BREAKING** (deployment): the existing `observability` schema is emptied before the first deploy; the legacy service must be stopped first.

## Capabilities

### New Capabilities
- `observability-store`: PostgreSQL schema of the functional projection and ingestion metadata, its migrations, and data retention.

### Modified Capabilities
- None (DB readiness is specified within `observability-store`).

## Impact

- `pom.xml`: remove `h2`; add `postgresql`, `liquibase-core` (tests only applies migrations), `liquibase-maven-plugin`, Testcontainers PostgreSQL (test).
- New workflow `.github/workflows/db_migration.yml` (GitHub Environment secrets `OBSERVABILITY_DATASOURCE_*`).
- `src/main/resources`: datasource/Liquibase properties, `db/changelog/` baseline.
- New JPA entities for the projection and metadata tables; retention job.
- Helm values (dev/uat/prod): datasource URL/username env and password secret.
- Tests switch from H2 to Testcontainers PostgreSQL (Docker required for `mvn verify`).


