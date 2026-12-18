# service-platform Specification

## Purpose

Defines the runtime baseline, identity metadata, HTTP base path and in-cluster exposure of the pagoPA Node Sentinel service.

## Requirements

### Requirement: Java 25 runtime baseline
The service SHALL compile with Java release 25 and run on a Java 25 runtime, both in local Maven builds and in the container image.

#### Scenario: Maven build
- **WHEN** `mvn clean verify` runs on JDK 25
- **THEN** the build and all tests succeed

#### Scenario: Container image
- **WHEN** the Docker image is built and started
- **THEN** the application starts on a Java 25 JRE and `/actuator/health` returns `UP`

### Requirement: Service identity metadata
The service SHALL expose its identity as name `pagoPA Node Sentinel`, artifactId `pagopa-node-sentinel`, description `Microservice that monitors pagoPA Node health` and the project version.

#### Scenario: Info endpoint
- **WHEN** a client calls `GET /actuator/info`
- **THEN** the response contains the application name, artifactId, version and description above

#### Scenario: OpenAPI metadata
- **WHEN** the OpenAPI document is generated
- **THEN** its `info.title` is `pagopa-node-sentinel` and `info.description` is the service description

### Requirement: Root context path
The service SHALL serve all HTTP endpoints, including actuator and OpenAPI, at the root context path `/`; the external `/pagopa-node-sentinel` prefix is handled by the cluster ingress, not by the service.

#### Scenario: Health probes at root
- **WHEN** Kubernetes probes call `/actuator/health/liveness` and `/actuator/health/readiness`
- **THEN** both return HTTP 200

#### Scenario: Prefixed path not served by the pod
- **WHEN** a client calls the pod directly on `GET /pagopa-node-sentinel/actuator/health`
- **THEN** the service returns HTTP 404

### Requirement: OpenAPI server list
The OpenAPI document SHALL list `http://localhost:8080` and a templated server whose `host` variable enumerates the dev, uat and prod API hosts and whose `basePath` defaults to `/pagopa-node-sentinel`.

#### Scenario: Servers in generated document
- **WHEN** `openapi/openapi.json` is regenerated
- **THEN** it contains the localhost server and the templated server with hosts `api.dev.platform.pagopa.it`, `api.uat.platform.pagopa.it`, `api.platform.pagopa.it`

### Requirement: Cluster exposure via HAProxy
In every environment the service SHALL be exposed through HAProxy on host `haproxy.nodo-aux.internal.<env>platform.pagopa.it` (`dev.`, `uat.`, none for prod) with path `/pagopa-node-sentinel/`, stripping the `/pagopa-node-sentinel` prefix before forwarding (rewrite to `/\1`) and with HAProxy health checks enabled.

#### Scenario: Dev routing
- **WHEN** a request reaches `https://haproxy.nodo-aux.internal.dev.platform.pagopa.it/pagopa-node-sentinel/actuator/health`
- **THEN** the service receives `GET /actuator/health` and the client gets HTTP 200

#### Scenario: No legacy ingress
- **WHEN** helm values for any environment are rendered
- **THEN** no NGINX `ingress` with placeholder host is created
