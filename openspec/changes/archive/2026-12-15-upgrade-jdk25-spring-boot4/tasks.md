# Tasks

## 1. Build baseline (pom)

- [X] 1.1 Set parent to latest Spring Boot 4.x GA, `java.version` 25, artifactId `pagopa-node-sentinel`, name `pagoPA Node Sentinel`, description `Microservice that monitors pagoPA Node health`; remove TODO comments; verify `mvn -q help:effective-pom` resolves
- [X] 1.2 Align dependencies per design (webmvc, validation, actuator, aspectj, data-jpa, h2, cache + caffeine, openfeign via `spring-cloud-dependencies` BOM, modelmapper, springdoc 3.x, commons-lang3, logback-ecs-encoder, lombok, devtools, config-processor, test + webmvc-test; drop explicit `spring-data-jpa` and `hibernate-core` pin); verify `mvn dependency:tree` shows Hibernate 7 and a single OpenFeign version from the BOM
- [x] 1.3 Bump JaCoCo (≥0.8.14) and sonar-maven-plugin; verify `mvn -DskipTests package` builds on JDK 25

## 2. Code migration

- [x] 2.1 Move main/test sources to package `it.gov.pagopa.node.sentinel`, update `ResponseValidator` pointcut and any `logback-spring.xml` package refs, remove related TODOs; verify `grep -r "it.gov.pagopa.microservice" src` is empty
- [x] 2.2 Adapt `MappingsConfiguration` and the Feign handler in `ErrorHandler` to the upgraded libraries if needed; verify compile
- [x] 2.3 Migrate Jackson usages to Jackson 3 (`WebMvcConfiguration`, `ErrorHandler`, `OpenApiGenerationTest`) and test imports to Boot 4 packages; verify `mvn compile test-compile`
- [x] 2.4 Keep `server.servlet.context-path=/` in main and test properties (TODOs removed), real info values in test properties; verify `ApplicationTest` passes
- [x] 2.5 Set OpenAPI server hosts (`api.dev|uat.platform.pagopa.it`, `api.platform.pagopa.it`, default dev) and `basePath` default `/pagopa-node-sentinel` in `OpenApiConfig`; verify `OpenApiGenerationTest` passes and `openapi/openapi.json` is regenerated with new info/servers
- [x] 2.6 Run `mvn clean verify` on JDK 25; verify all tests green and JaCoCo report produced

## 3. Container and CI

- [x] 3.1 Update Dockerfile: JDK 25 Maven build image with valid pinned digest, fix runtime digests, `-Djarmode=tools extract --layers` (no `--launcher`, keeps `application.jar` for AOT cache); verify `docker build .` succeeds and container returns `UP` on `/actuator/health`
- [x] 3.2 Set `java-version: '25'` in `.github/workflows/update_code.yml`; verify YAML is valid

## 4. Helm

- [x] 4.0 Upgrade `microservice-chart` to 8.9.1 in `helm/Chart.yaml`; verify `helm dependency update helm` succeeds
- [x] 4.1 In `values-{dev,uat,prod}.yaml` replace `ingress` with `haproxy` (host `haproxy.nodo-aux.internal.{dev.|uat.|}platform.pagopa.it`, path `/pagopa-node-sentinel/`, `rewriteTarget: "/\\1"`, `haproxy.org/check: "true"`), keep probe paths at `/actuator/health/{liveness,readiness}`, set `image.repository` in uat/prod; verify `helm dependency update helm && helm template helm -f helm/values-dev.yaml` renders a HAProxy route with the `replace-path` backend snippet and no NGINX ingress for every env

## 5. Docs

- [x] 5.1 Resolve README TODOs (description, TOC, tech stack list matching final deps, local run at `/` and external prefix `/pagopa-node-sentinel`); verify `grep -n TODO README.md` is empty
- [x] 5.2 Update LOG.md per AGENTS.md template (done/missing, model name and version)

