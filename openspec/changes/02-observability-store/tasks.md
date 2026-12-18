# Tasks

## 1. Dependencies and configuration

- [x] 1.1 In `pom.xml` add `spring-boot-starter-data-jpa` (removed by `01-platform-hardening`), `org.postgresql:postgresql`, and as test dependencies `spring-boot-starter-liquibase`, `spring-boot-testcontainers` and `org.testcontainers:testcontainers-postgresql`; configure `liquibase-maven-plugin` (changelog, `OBSERVABILITY_DATASOURCE_*` env, `defaultSchemaName=observability`); verify `mvn -q dependency:resolve` succeeds
- [x] 1.2 Add datasource (`reWriteBatchedInserts=true`), JPA (`ddl-auto=validate`, `open-in-view=false`, default schema `observability`, batching per design D7) and `sentinel.retention.*` properties to `application.yaml` and `application-local.yaml`; verify keys match design D7/D10
- [x] 1.3 Add the test image (`postgres:16` + `postgresql-16-partman`), an init script reproducing the platform pipeline (role `observability`, schema, `pg_partman` in `partman`, grants) and a shared Testcontainers configuration (`JdbcConnectionDetails` as `observability`, design D9); make `ApplicationTest` and `OpenApiGenerationTest` use it; verify `mvn verify` passes
- [x] 1.4 Add `.github/workflows/db_migration.yml` (design D1); verify the workflow file is valid YAML and rejects an unsupported environment before the migration job

## 2. Baseline schema

- [x] 2.1 Create `db/changelog/db.changelog-master.yaml` and `changes/0001-observability-store.sql` with `payment`, `attempt`, `recipient`, the three partitioned transition tables, the partitioned `ingestion_inbox`, `ingestion_anomaly` and the `partman.create_parent` registrations (design D3–D6); verify the service starts on an empty schema
- [ ] 2.2 Hand over the platform pipeline step for `nodo-aux-db-schema-pipelines.yml` (`pg_partman`, grants, `pg_cron` job, design D6) to the platform team; verify on dev that the job exists in `cron.job` and that a re-run of the pipeline is idempotent
- [x] 2.3 Add a migration test asserting all baseline tables exist, partitions exist for the next 7 days, no schema/role/grant/extension statement is in the changelog, a restart re-applies nothing, and no payload/amount/debtor column exists; verify it passes

## 3. Persistence model

- [x] 3.1 Implement JPA entities (`SEQUENCE` ids with `allocationSize` = `INCREMENT BY`, `LAZY` transitions `@OrderBy("id")`, no cascade remove) and Spring Data repositories; verify the context starts with `ddl-auto=validate` and a test inserting 200 transitions issues batched statements
- [x] 3.2 Add repository tests: payment key uniqueness, inbox key uniqueness on (enqueued time, key), transition read order, removed owner hides its transitions; verify they pass

## 4. Retention

- [x] 4.1 Enable scheduling and implement the row retention job (transaction-level advisory lock per batch, batched deletes, order per design D8, errors logged and not propagated); verify the job bean runs on the configured cron
- [x] 4.2 Add retention tests covering every scenario in the spec (expired/non-expired attempt, recent/old payment without children, partition drop for transitions and inbox, multi-batch backlog, failure mid-run, two instances); verify they pass

## 5. Readiness and deployment

- [x] 5.1 Add the DB and the partition health indicators to the readiness group; verify readiness is `DOWN` with the DB stopped or tomorrow's partition missing, and `UP` otherwise
- [x] 5.2 Add `OBSERVABILITY_DATASOURCE_*` env/secret entries to `helm/values-{dev,uat,prod}.yaml`; verify `helm template` renders them
- [ ] 5.3 Document local DB setup, extension prerequisites, the migration command, the Docker requirement for tests, the DB migration workflow and the cutover steps in `README.md`; verify the documented local run works

## Workflow follow-up

- Verify the change with `openspec-verify-change`, then archive it.
- Next slice: `re-ingestion`.

