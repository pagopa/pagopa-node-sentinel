# Spec Delta

## Purpose

Defines the runtime baseline, identity metadata, HTTP base path and in-cluster exposure of the pagoPA Node Sentinel service.

## ADDED Requirements

### Requirement: Java 25 runtime baseline
The service SHALL compile with Java release 25 and run on a Java 25 runtime, both in local Maven builds and in the container image.

#### Scenario: Maven build
- **WHEN** `mvn clean verify` runs on JDK 25
- **THEN** the build and all tests succeed

#### Scenario: Container image
- **WHEN** the Docker image is built and started
- **THEN** the application starts on a Java 25 JRE and `/pagopa-node-sentinel/actuator/health` returns `UP`

### Requirement: Service identity metadata
The service SHALL expose its identity as name `pagoPA Node Sentinel`, artifactId `pagopa-node-sentinel`, description `Microservice that monitors pagoPA Node health` and the project version.

#### Scenario: Info endpoint
- **WHEN** a client calls `GET /pagopa-node-sentinel/actuator/info`
- **THEN** the response contains the application name, artifactId, version and description above

#### Scenario: OpenAPI metadata
- **WHEN** the OpenAPI document is generated
- **THEN** its `info.title` is `pagopa-node-sentinel` and `info.description` is the service description

### Requirement: HTTP base path
The service SHALL serve all HTTP endpoints, including actuator and OpenAPI, under the context path `/pagopa-node-sentinel`.

#### Scenario: Health probes under base path
- **WHEN** Kubernetes probes call `/pagopa-node-sentinel/actuator/health/liveness` and `/readiness`
- **THEN** both return HTTP 200

#### Scenario: Root path not served
- **WHEN** a client calls `GET /actuator/health`
- **THEN** the service returns HTTP 404

### Requirement: OpenAPI server list
The OpenAPI document SHALL list `http://localhost:8080` and a templated server whose `host` variable enumerates the dev, uat and prod API hosts and whose `basePath` defaults to `/pagopa-node-sentinel`.

#### Scenario: Servers in generated document
- **WHEN** `openapi/openapi.json` is regenerated
- **THEN** it contains the localhost server and the templated server with hosts `api.dev.platform.pagopa.it`, `api.uat.platform.pagopa.it`, `api.platform.pagopa.it`

### Requirement: Cluster exposure via HAProxy
In every environment the service SHALL be exposed through HAProxy on host `haproxy.nodo-aux.internal.<env>platform.pagopa.it` (`dev.`, `uat.`, none for prod) with path `/pagopa-node-sentinel/`, forwarding the path unchanged (no rewrite) and with HAProxy health checks enabled.

#### Scenario: Dev routing
- **WHEN** a request reaches `https://haproxy.nodo-aux.internal.dev.platform.pagopa.it/pagopa-node-sentinel/actuator/health`
- **THEN** it is routed to the service and returns HTTP 200

#### Scenario: No legacy ingress
- **WHEN** helm values for any environment are rendered
- **THEN** no NGINX `ingress` with placeholder host is created


