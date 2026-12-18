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
- Caffeine
- springdoc-openapi
- Jackson 3
- MapStruct
- Lombok

---

## Deployment Prerequisites

- Entra ID app registration of the API exposing the scope `api://<app-id>/Console.Access` and the app roles `Reader` and `Operator`, with the operator groups assigned to the roles.
- `requestedAccessTokenVersion: 2` in its manifest, and its client id (the `aud` of v2 access tokens) set as `api_audience` in `infra/env/*/terraform.tfvars` and as `ENTRA_API_AUDIENCE` in `helm/values-*.yaml`.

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

To run the **Junit** tests (`*Test`) and the integration tests (`*IT`, WireMock JWKS):

`mvn clean verify`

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
