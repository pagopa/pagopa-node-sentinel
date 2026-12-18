# 🛡️ PagoPA Node Sentinel

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=pagopa_pagopa-node-sentinel&metric=alert_status)](https://sonarcloud.io/dashboard?id=pagopa_pagopa-node-sentinel)
[![Integration Tests](https://github.com/pagopa/pagopa-node-sentinel/actions/workflows/ci_integration_test.yml/badge.svg?branch=main)](https://github.com/pagopa/pagopa-node-sentinel/actions/workflows/ci_integration_test.yml)

Microservice that monitors pagoPA Node health.

The service runs at context path `/`; in the cluster it is exposed via HAProxy under `/pagopa-node-sentinel` (prefix stripped before reaching the pod).

- [Api Documentation 📖](#api-documentation-)
- [Technology Stack](#technology-stack)
- [Deployment Prerequisites](#deployment-prerequisites)
- [Start Project Locally 🚀](#start-project-locally-)
- [Develop Locally 💻](#develop-locally-)
- [Contributors 👥](#contributors-)

---

## Api Documentation 📖

See the [OpenApi 3 here.](https://editor.swagger.io/?url=https://raw.githubusercontent.com/pagopa/pagopa-node-sentinel/main/openapi/openapi.json)

---

## Technology Stack

- Java 25
- Spring Boot 4 (Spring Web MVC on virtual threads, Validation, Actuator, Cache)
- Spring Security OAuth2 resource server (Entra ID access tokens)
- Spring Cloud OpenFeign
- Spring Data JPA (Hibernate) on PostgreSQL 16, with `pg_partman` daily partitions
- Liquibase (run only by the DB migration workflow and by the tests)
- Caffeine
- springdoc-openapi
- Jackson 3
- MapStruct
- Lombok

---

## Deployment Prerequisites

- Entra ID app registration of the API exposing the scope `api://<app-id>/Console.Access` and the app roles `Reader` and `Operator`, with the operator groups assigned to the roles.
- `requestedAccessTokenVersion: 2` in its manifest, and its client id (the `aud` of v2 access tokens) set as `api_audience` in `infra/env/*/terraform.tfvars` and as `ENTRA_API_AUDIENCE` in `helm/values-*.yaml`.
- PostgreSQL (`nodo-aux` Flexible Server): `pg_partman` and `pg_cron` allowed in `azure.extensions`, `pg_cron` in `shared_preload_libraries`, server time zone UTC.
- Platform pipeline `nodo-aux-db-schema-pipelines.yml` run for the environment: role and schema `observability`, `pg_partman` in schema `partman` with the Azure grants, and the hourly `pg_cron` job `observability-partman-maintenance` (`partman.run_maintenance` on the `observability.%` partition sets). `src/test/resources/db/platform-init.sql` reproduces this step, without the job, for tests and local runs.
- Key Vault secret `db-observability-password`; GitHub Environment secrets `OBSERVABILITY_DATASOURCE_URL`, `OBSERVABILITY_DATASOURCE_USERNAME`, `OBSERVABILITY_DATASOURCE_PASSWORD` for the migration workflow.

### Database migration

The service never changes the schema (`ddl-auto=validate`, no Liquibase at runtime): it fails at startup if a migration is missing.
Run the **DB migration** workflow (`.github/workflows/db_migration.yml`, manual, choose `dev`, `uat` or `prod`) before every release that adds a changeset. It runs:

`mvn -B process-resources liquibase:update`

with the `OBSERVABILITY_DATASOURCE_*` variables. The changelog stops before any change if `pg_partman` is missing.

### Cutover from the legacy `nodo-observability`

1. Allow the extensions on the server and run the platform pipeline for the environment.
2. Scale the legacy `nodo-observability` deployment to 0, so its Event Hubs consumer stops.
3. Run the DB migration workflow for the environment.
4. Deploy Nodo Sentinel.
5. Rollback: scale Nodo Sentinel to 0 and redeploy the legacy service on its own schema copy; its consumer resumes from its own checkpoints.

Data restarts from zero: the legacy data is not migrated.

---

## Start Project Locally 🚀

### Prerequisites

- docker

### Run docker container

from `./docker` directory

`sh ./run_docker.sh local`

ℹ️ Note: for PagoPa ACR is required the login `az acr login -n <acr-name>`

---

## Develop Locally 💻

### Prerequisites

- git
- maven
- jdk-25
- docker

### Local database

PostgreSQL 16 with `pg_partman`, prepared like the platform pipeline (role/password `observability`):

```sh
docker build -t sentinel-postgres-partman:16 src/test/resources/db
docker run -d --name sentinel-pg -p 5432:5432 -e POSTGRES_PASSWORD=postgres \
  -v "$PWD/src/test/resources/db/platform-init.sql:/docker-entrypoint-initdb.d/platform-init.sql" \
  sentinel-postgres-partman:16
```

Apply the migrations:

```sh
export OBSERVABILITY_DATASOURCE_URL=jdbc:postgresql://localhost:5432/postgres
export OBSERVABILITY_DATASOURCE_USERNAME=observability
export OBSERVABILITY_DATASOURCE_PASSWORD=observability
mvn -B process-resources liquibase:update
```

The `local` profile connects to this database by default.

### Run the project

Start the springboot application with this command:

`mvn spring-boot:run -Dspring.profiles.active=local`

The application is then available at `http://localhost:8080`
(e.g. health check: `http://localhost:8080/actuator/health`).

### Spring Profiles

- **local**: to develop locally.
- _default (no profile set)_: The application gets the properties from the environment (for Azure).

### Testing 🧪

#### Unit testing

To run the **Junit** tests (`*Test`) and the integration tests (`*IT`, WireMock JWKS, Testcontainers PostgreSQL):

`mvn clean verify`

Docker is required: the tests build `src/test/resources/db/Dockerfile` (PostgreSQL 16 + `pg_partman`) and apply the real changelog. The test JVMs run in UTC.

ℹ️ Note: on Windows with Rancher Desktop, Testcontainers may fail on the Docker named pipe (`Bad chunk header`). Run Maven inside WSL instead (JDK 25 and Maven via SDKMAN, `JAVA_HOME` pointing to the Linux JDK, Rancher Desktop WSL integration enabled).

#### Integration testing

From `./integration-test/src`

1. `yarn install`
2. `yarn test`

#### Performance testing

install [k6](https://k6.io/) and then from `./performance-test/src`

1. `k6 run --env VARS=local.environment.json --env TEST_TYPE=./test-types/load.json main_scenario.js`

---

## Contributors 👥


Made with ❤️ by PagoPa S.p.A.

### Maintainers

See `CODEOWNERS` file
