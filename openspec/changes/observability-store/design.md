# Design

## Context

- See proposal.md for motivation. Requirements are in `specs/observability-store/spec.md`.
- Legacy reference: `pagopa-node-technical-support-worker`:
  - `src/main/resources/db/observability/changes/0001..0012`;
  - `ProjectionRepository#sweepExpired`, `RetentionCleaner`, `IngestionProjectionWriter`;
  - `.github/workflows/05_db_migration_with_github_runner.yml`.
- The current project is a Spring Boot 4 / Java 25 skeleton with `spring-boot-starter-data-jpa` and H2. It has no persistence code.
- The service runs as a single pod (DR phase 1: HPA min = max = 1).

## Goals / Non-Goals

**Goals:**

- A clean baseline schema aligned with the DR data layer, with legacy fixes applied.
- A simple retention job: no hand-tuned lock or statement timeouts, no JTA workarounds.

**Non-Goals:**

- Tables owned by later slices:
  - `primitive_call`, `primitive_count`, `primitive_warning` (primitive-monitoring);
  - `outbox_event`, `projection_meta` (live-updates);
  - `audit_record` (audit, last slice).
- Writing the projection (re-ingestion slice) or reading it (query API slice).

## Decisions

### D1 – Liquibase in a dedicated GitHub Action

`.github/workflows/db_migration.yml` is a port of the legacy workflow:
- trigger: `workflow_dispatch` with a choice input (`dev`, `uat`, `prod`);
- a validation job checks the input first; only then does a job start on the self-hosted runner of that environment, bound to its GitHub Environment (approval protections apply);
- the migration job sets up JDK 25 and runs `mvn -B process-resources liquibase:update`, with credentials from the Environment secrets `OBSERVABILITY_DATASOURCE_URL/USERNAME/PASSWORD`;
- the `liquibase-maven-plugin` is configured in `pom.xml` with `defaultSchemaName=observability`.

The service runs with `spring.liquibase.enabled=false` and `ddl-auto=validate`. A missing migration therefore makes startup fail and never changes the schema. Tests enable Liquibase so that they run against the real changelog.

- **Rationale:** DDL rights and migration timing stay outside the runtime, consistent with the other service. Requested by the user.
- **Alternative rejected:** Liquibase at startup. It is simpler, but it needs DDL rights on the app role and makes migrations implicit.

### D2 – One changeset file per slice

- Layout: `db/changelog/db.changelog-master.yaml` includes `changes/0001-observability-store.sql` (Liquibase formatted SQL).
- Each later slice appends its own file.
- **Rationale:** the schema grows with the features. No unused tables, no incremental `ALTER` noise.

### D3 – Baseline schema vs legacy / DR

| Element | Legacy | New | Why |
|---|---|---|---|
| `idx_payment_key` | present | **dropped** | Duplicates `uk_payment_key` |
| `payment.first_seen_at` | absent | **added** (NOT NULL) | Fixes a legacy bug: payments without attempts or recipients were deleted at the next hourly sweep, which lost the `position_*` timeline. **DR to be updated.** |
| `position` on attempt, recipient and transitions | JPA `@OrderColumn` | **dropped** | Transitions are append-only, so ordering by identity `id` is enough (D3.1). **DR to be updated.** |
| `recipient.expires_at` | nullable | NOT NULL (`first_seen_at + 60d`) | Deterministic retention |
| `ingestion_inbox.event_hub` | 128, then altered to 512 | 512 | Folds the legacy change into the baseline |
| `ingestion_anomaly.payment_token` | always `null` | populated | The token is visible to all operators |
| `CREATE INDEX CONCURRENTLY`, `DEFAULT 'UNKNOWN'` columns | present | n/a | Artefacts of incremental migration |

Unchanged from the legacy schema:
- column sizes: PA 11, NAV 18, token 128, ids 64, state 32, trigger 512;
- the `ON DELETE CASCADE` foreign keys;
- the indexes on state, psp, canale, stazione, token, `expires_at`, `attempt_started_at`, `transition_at`, and the anomaly key and time.

### D3.1 – Why `position` is not needed despite Event Hubs ordering

Event Hubs guarantees order only within a partition, so events of the same payment may arrive late or out of order. The legacy service never inserts a transition in the middle of a timeline. This was verified in `IngestionProjectionWriter`, which only does `timeline.add(...)` and in-place updates:
- **Order comes from the FSM, not from arrival or timestamps** (DR, Reliability). An "early" state is appended, and its unique predecessors are appended before it as `INFERRED`.
- **A late predecessor never creates a new row.** It is either rejected as a regression, or it corrects the already-inferred row in place: real `transition_at`, basis `SOURCE_EVENT`, trigger (`correctFirstInferredPaying`, `correctInferredRecipient`).
- **Several possible paths:** only the event state is appended and the entity is flagged `timeline_incomplete`.

Timeline order is therefore the append order. Appends for one entity are serialized by the per-payment row lock that the re-ingestion slice MUST hold. With that lock, the identity `id` is monotonic per entity and `ORDER BY id` gives the same order as the legacy `@OrderColumn`, without a column and without index renumbering.

**Constraint for later slices:** if a future rule must insert a transition between existing ones (for example, reordering by real timestamps), reintroduce `position` with its own changeset.

### D4 – Inbox expiry decided at insert time

`expires_at` is computed when the inbox row is written: 60 days for projected events, 1 day for primitive events. Retention then has a single rule, `expires_at <= now`, and no "kind" column is needed. The ingestion slices are responsible for setting the right expiry.

### D5 – JPA with Spring Data

- Entities: `Payment`, `Attempt`, `Recipient`, and one transition entity per type.
- Transitions are mapped as `@OneToMany` with `@OrderBy("id")`.
- Settings: `ddl-auto=validate` (Liquibase owns the DDL, D1) and `open-in-view=false`.
- **Alternative rejected:** plain JDBC. The aggregate-with-children model fits JPA, and JPA is already in the pom.

### D6 – Retention job

- Triggered by `@Scheduled(cron = "${observability.retention.cron:0 0 * * * *}")`. No ShedLock is needed with a single pod.
- Deletes run as native batches: `DELETE ... WHERE id IN (SELECT id ... LIMIT :batch)`, one transaction per batch, in this order: attempts, recipients, payments without children, inbox, anomalies. Child transitions go through the cascade.
- **Rationale:** short transactions never block ingestion for long. The default pool and statement timeouts replace the legacy `SET LOCAL lock_timeout/statement_timeout` tuning.

### D7 – Tests on real PostgreSQL

- Testcontainers with `@ServiceConnection`; H2 is removed.
- **Rationale:** the legacy H2 profiles forced `isPostgres()` branches into production code. The new code has no dialect branching.

### D8 – Configuration

- Environment variables: `OBSERVABILITY_DATASOURCE_URL`, `OBSERVABILITY_DATASOURCE_USERNAME`, `OBSERVABILITY_DATASOURCE_PASSWORD` (secret), `OBSERVABILITY_DATASOURCE_MAX_SIZE` (default 10).
- `observability.retention.days=60`, `observability.retention.primitive-inbox-days=1`, `observability.retention.batch-size=5000`.

## Risks / Trade-offs

- [Restart from zero loses history] → The projection is rebuilt from Event Hubs only within its retention. Accepted by the user.
- [Deploy before migration] → Startup fails on schema validation and the pod does not become ready, so no data is corrupted. Run the DB migration workflow before every release that adds a changeset.
- [Ordering by `id` relies on per-payment serialized writes] → This is a requirement on the re-ingestion slice (D3.1).
- [`mvn verify` needs Docker] → Documented in the README. CI runners provide Docker.
- [`payment.first_seen_at` and no `position` diverge from the DR ER] → Recorded here; the DR will be updated.

## Migration Plan

1. Scale the legacy `nodo-observability` deployment to 0, so its Event Hubs consumer stops.
2. In schema `observability`, drop all tables, including `databasechangelog` and `databasechangeloglock`.
3. Run the `DB migration` workflow for the environment; it creates the baseline.
4. Deploy Nodo Sentinel.
5. **Rollback:** scale Nodo Sentinel to 0, empty the schema, run the legacy migration workflow and redeploy legacy. Its consumer resumes from its own checkpoint container.
