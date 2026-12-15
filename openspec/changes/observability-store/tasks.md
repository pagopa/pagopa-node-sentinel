# Tasks

## 1. Dependencies and configuration

- [ ] 1.1 In `pom.xml` remove `h2`, add `org.postgresql:postgresql`, `org.liquibase:liquibase-core`, `spring-boot-testcontainers` and `org.testcontainers:postgresql` (test), and configure `liquibase-maven-plugin` (changelog, `OBSERVABILITY_DATASOURCE_*` env, `defaultSchemaName=observability`); verify `mvn -q dependency:resolve` succeeds
- [ ] 1.2 Add datasource, JPA (`ddl-auto=validate`, `open-in-view=false`, default schema `observability`), `spring.liquibase.enabled=false` and `observability.retention.*` properties to `application.properties` and `application-local.properties`; verify keys match design D1/D8
- [ ] 1.3 Add a Testcontainers PostgreSQL test configuration (`@ServiceConnection`, Liquibase enabled in tests only) and make `ApplicationTest` and `OpenApiGenerationTest` use it; verify `mvn verify` passes

## 2. Baseline schema

- [ ] 2.1 Create `db/changelog/db.changelog-master.yaml` and `changes/0001-observability-store.sql` with `payment`, `payment_transition`, `attempt`, `attempt_transition`, `recipient`, `recipient_transition`, `ingestion_inbox`, `ingestion_anomaly` as per design D3; verify the service starts on an empty schema
- [ ] 2.2 Add a migration test asserting all baseline tables exist, a restart re-applies nothing, and no payload/amount/debtor column exists; verify it passes

## 3. Persistence model

- [ ] 3.1 Implement JPA entities and Spring Data repositories for projection and metadata tables (transitions `@OrderBy("id")`, cascade remove); verify the context starts with `ddl-auto=validate`
- [ ] 3.2 Add repository tests: payment key uniqueness, inbox key uniqueness, transition read order, cascade removal; verify they pass

## 4. Retention

- [ ] 4.1 Enable scheduling and implement the retention job (batched deletes, one transaction per batch, order per design D6, errors logged and not propagated); verify the job bean runs on the configured cron
- [ ] 4.2 Add retention tests covering every scenario in the spec (expired/non-expired attempt, recent/old payment without children, primitive vs projected inbox, multi-batch backlog, failure mid-run); verify they pass

## 5. Readiness and deployment

- [ ] 5.1 Ensure the DB health indicator is part of the readiness group; verify readiness is `DOWN` (503) with the DB stopped and `UP` with it running
- [ ] 5.2 Add `OBSERVABILITY_DATASOURCE_*` env/secret entries to `helm/values-{dev,uat,prod}.yaml`; verify `helm template` renders them
- [ ] 5.3 Document local DB setup and migration command, the Docker requirement for tests, the DB migration workflow and the cutover steps (design Migration Plan) in `README.md`; verify the documented local run works

## Workflow follow-up

- Verify the change with `openspec-verify-change`, then archive it.
- Next slice: `re-ingestion` (Event Hubs consumer, admission, inbox, FSM, anomalies, checkpoint fix).

