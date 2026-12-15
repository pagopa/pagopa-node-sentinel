# Design

## Context

Template scaffold on Spring Boot 3.2.3 / Java 17 (`pom.xml`), while CI (`ci_code_review.yml`, `cd_release_deploy.yml`) already uses JDK 25 and README declares Spring Boot 4. Observed facts that shape the approach:
- AOP (`LoggingAspect`, `ResponseValidator`) and `commons-lang3` are only available transitively (via JPA / springdoc).
- JPA, H2, Hibernate, cache/Caffeine are not used yet but are needed for upcoming features (multiple databases, external API calls); OpenFeign is used by `ErrorHandler.handleFeignException`; ModelMapper by `MappingsConfiguration`.
- `hibernate-core` is pinned to 6.1.3 and `spring-data-jpa` is declared alongside its starter (redundant).
- Jackson `ObjectMapper` (`com.fasterxml.jackson.databind`) is used in `WebMvcConfiguration`, `ErrorHandler`, `OpenApiGenerationTest`.
- `OpenApiGenerationTest` uses `@AutoConfigureMockMvc` from `org.springframework.boot.test.autoconfigure.web.servlet`.
- Dockerfile build stage uses a Maven/Corretto 21 image, runtime digests are malformed (`sha256:sha256:`), and it extracts with `-Djarmode=layertools`.
- `update_code.yml` uses Java 21.

## Goals / Non-Goals

**Goals:** compile/run on JDK 25 + latest Spring Boot 4.x GA; dependency set aligned to Boot 4 BOMs without redundant pins; resolve in-scope TODOs; keep existing behaviour (error format, request-id header, CORS, logging) unchanged.

**Non-Goals:** new business features; TODOs listed as out of scope in proposal; changing CI templates already on JDK 25.

## Decisions

- **Spring Boot version**: latest 4.0.x/4.x GA from Maven Central at implementation time (Boot has no formal LTS; latest GA is the closest). Keep `spring-boot-starter-parent` as parent.
- **Starters (Boot 4 modular naming)**: `spring-boot-starter-webmvc`, `-validation`, `-actuator`, `-aspectj` (replaces transitive AOP), `spring-boot-starter-webmvc-test` + `spring-boot-starter-test` (test). Keep `spring-boot-devtools`, `spring-boot-configuration-processor`, Lombok (version managed by Boot, JDK 25 compatible). Alternative (keep deprecated `starter-web`) rejected: deprecated in Boot 4.
- **Kept deps**: `spring-boot-starter-data-jpa` (Hibernate 7 managed by Boot), `h2` (runtime, until real DB drivers are added with the DB feature), `spring-boot-starter-cache` + `caffeine`, `spring-cloud-starter-openfeign`, `modelmapper` (latest 3.x). `MappingsConfiguration` and the Feign handler stay.
- **Removed pins**: explicit `spring-data-jpa` (comes with the starter) and `hibernate-core` 6.1.3 (incompatible with Boot 4).
- **Spring Cloud**: import `spring-cloud-dependencies` BOM (release train compatible with the chosen Boot 4.x, e.g. 2025.1.x) in `dependencyManagement`; OpenFeign version comes from the BOM. Alternative (hardcoded openfeign version) rejected: drifts from Boot.
- **Explicit deps**: `org.apache.commons:commons-lang3` (Boot-managed), `springdoc-openapi-starter-webmvc-ui` 3.x (Boot 4 line), `logback-ecs-encoder` latest 1.x.
- **Jackson 3**: Boot 4 defaults to Jackson 3 (`tools.jackson.*`). Migrate `ObjectMapper` usages to `tools.jackson.databind.json.JsonMapper`/`ObjectMapper`; annotations stay in `com.fasterxml.jackson.annotation`. Alternative (Jackson 2 compatibility module) rejected: transitional only.
- **Test slice imports**: `@AutoConfigureMockMvc` → `org.springframework.boot.webmvc.test.autoconfigure`.
- **Build plugins**: `java.version` = 25; JaCoCo ≥ 0.8.14 (Java 25 class files); `sonar-maven-plugin` latest 5.x.
- **Package rename**: move to `it.gov.pagopa.node.sentinel` (main+test); update pointcut `execution(* it.gov.pagopa.node.sentinel.controller.*.*(..))`; check `logback-spring.xml` for package refs.
- **Context path**: keep `server.servlet.context-path=/` in main and test properties (template default, TODO removed); helm probes stay `/actuator/health/{liveness,readiness}`. The external prefix `/pagopa-node-sentinel` is stripped by HAProxy. Alternative (context path `/pagopa-node-sentinel` end-to-end, no rewrite) rejected: the service must stay prefix-agnostic.
- **OpenAPI servers**: `host` enum `api.dev.platform.pagopa.it`, `api.uat.platform.pagopa.it`, `api.platform.pagopa.it`, default `api.dev.platform.pagopa.it`; `basePath` default `/pagopa-node-sentinel` (assumed; adjust when APIM path is fixed).
- **Helm**: replace `ingress` block with
  ```yaml
  haproxy:
    create: true
    host: "haproxy.nodo-aux.internal.<env>platform.pagopa.it"
    path: "/pagopa-node-sentinel/"
    rewriteTarget: "/\\1"
    annotations:
      haproxy.org/check: "true"
  ```
  `rewriteTarget` strips the prefix: chart 8.9.1 renders `haproxy.org/backend-config-snippet: http-request replace-path ^/pagopa-node-sentinel//?(.*) /\1` on the main and canary Services, so `/pagopa-node-sentinel/x` reaches the pod as `/x`. Set `image.repository: ghcr.io/pagopa/pagopa-node-sentinel` in uat/prod. Upgrade `microservice-chart` dependency in `helm/Chart.yaml` from 8.8.0 to 8.9.1.
- **Dockerfile**: build stage `maven:3.10.2-amazoncorretto-25-al2023` (pinned digest), fix runtime digests, extraction via `java -Djarmode=tools -jar application.jar extract --layers --destination extracted` (layertools removed in Boot 4). No `--launcher`: it drops `application.jar` in favour of `JarLauncher`, breaking `-jar application.jar` and the AOT cache training; without it each layer holds `application.jar` + `lib/` as in Spring's AOT/CDS guidance. Use `groupadd` (Ubuntu-based temurin image) and `WORKDIR /app` owned by `spring`: copying the layers into `/` fails because `/lib` is a symlink, and the AOT training writes `app.aot` in the working directory.
- **Test properties**: replace placeholders with real info values so tests mirror runtime.

## Risks / Trade-offs

- [springdoc 3 / Boot 4 API drift breaks `OpenApiConfig` customizers] → compile and run `OpenApiGenerationTest`; adapt to new API.
- [Jackson 3 behaviour changes (e.g. date defaults, exceptions now unchecked)] → `ErrorHandler`/`WebMvcConfiguration` adjusted; tests cover CORS parse and error responses.
- [Chart 8.9.1 changes values schema] → check release notes and render with `helm template` for every env.
- [Spring Cloud train not yet aligned with latest Boot 4.x] → pick the newest Boot 4.x supported by the latest Spring Cloud GA.
- [JPA autoconfig needs a datasource at startup (tests, AOT training in Dockerfile)] → keep H2 on the runtime classpath for now.
- [Docker digests stale] → resolve current digests at implementation time with `docker buildx imagetools inspect`.
- [`HomeController` redirects to `/swagger-ui.html` without the external prefix] → accepted: hidden endpoint, Swagger UI reachable at `/pagopa-node-sentinel/swagger-ui.html` via HAProxy.

## Migration Plan

Single PR. Rollback = revert PR; no data migration (no schema/data yet).

## Open Questions

- Final APIM base path for the OpenAPI `basePath` default (spec assumes `/pagopa-node-sentinel`, i.e. the external HAProxy prefix).

