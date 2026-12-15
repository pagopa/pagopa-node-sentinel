# Proposal

## Why

The project is still the raw `template-java-spring-microservice` scaffold: Spring Boot 3.2 / Java 17 in `pom.xml`, a Java 21 Maven build image, placeholder identity (`microservice`, `Your Name`) and many unresolved TODOs. Workflows and README already declare Java 25 / Spring Boot 4, so the code must be aligned before any feature work starts.

## What Changes

- Upgrade runtime to **JDK 25** and **Spring Boot 4.x** (latest GA), with Boot 4–compatible springdoc, Jackson 3, Lombok, JaCoCo and Sonar plugin versions. **BREAKING** (platform baseline).
- Keep persistence (JPA/Hibernate, H2), cache (Caffeine), HTTP client (OpenFeign) and ModelMapper dependencies, since the service will query several databases and call external APIs; align them to Boot 4 / Spring Cloud BOMs, drop redundant explicit pins (`spring-data-jpa`, `hibernate-core` 6.1.3); add explicitly what was only transitive (AspectJ, commons-lang3).
- Set project identity: artifactId `pagopa-node-sentinel`, name `pagoPA Node Sentinel`, description `Microservice that monitors pagoPA Node health`.
- Rename Java package `it.gov.pagopa.microservice` → `it.gov.pagopa.node.sentinel` (main + test, AOP pointcuts).
- Keep the service context path at `/`; expose it externally under `/pagopa-node-sentinel` (HAProxy strips the prefix); set OpenAPI server hosts per environment.
- Replace helm `ingress` with `haproxy` routing on `haproxy.nodo-aux.internal.{dev.|uat.|}platform.pagopa.it`, path `/pagopa-node-sentinel/`, `rewriteTarget: "/\\1"` (prefix stripped before reaching the pod); fix `image.repository` TODOs; upgrade `microservice-chart` to 8.9.1.
- Fix Dockerfile (JDK 25 build image, malformed digests, Boot 4 jar extraction) and `update_code.yml` Java version.
- Resolve TODOs in `pom.xml`, `src/**`, test properties, helm values and README; regenerate `openapi/openapi.json`.

Out of scope: TODOs in `infra/`, `sops.sh`, `.devops/`, `.identity/`, `docker/`, `postman-collection/`, `integration-test/`, `performance-test/`.

## Capabilities

### New Capabilities
- `service-platform`: runtime baseline, service identity metadata, HTTP base path and cluster exposure of the Node Sentinel service.

### Modified Capabilities

## Impact

- `pom.xml`, `Dockerfile`, `.github/workflows/update_code.yml`
- All Java sources/tests (package move), `application*.properties`, `logback-spring.xml` if package-bound
- `helm/Chart.yaml`, `helm/values-{dev,uat,prod}.yaml`, `README.md`, `openapi/openapi.json`
- Info/OpenAPI metadata change; in-cluster paths stay at `/`, external URLs are prefixed with `/pagopa-node-sentinel`

