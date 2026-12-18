# Design

## Context

- See proposal.md. Requirements: `specs/api-access/spec.md`, `specs/service-platform/spec.md`. Project rules: `AGENTS.md`.
- Current skeleton: Spring Boot 4.2, `application.properties`, `LoggingAspect` (logs method arguments and results at debug), `ErrorHandler` with a custom `ProblemJson`, `RequestFilter`, `WebMvcConfiguration` with a CORS `*` configuration, H2, ModelMapper, OpenFeign, ECS encoder in `logback-spring.xml`.
- Legacy: APIM `validate-jwt` on the MSAL **ID token**, backend decodes without validation, backend also reachable through the cluster ingress.
- Constraints: organization policy requires all traffic through APIM; the backend has no client other than the frontend; single deployment; no PgBouncer.

## Goals / Non-Goals

**Goals:** defence in depth on authentication (APIM and service), roles ready for the slices, OER logging and RFC 9457 errors as shared foundations, template cleaned according to `AGENTS.md`.

**Non-Goals:** business endpoints (later changes), audit records (`10-operator-audit`), metrics (`07-self-monitoring`), frontend changes (backlog).

## Decisions

### D1 – Access token and app roles
- Entra app registration of the API exposes scope `api://<app-id>/Console.Access` and app roles `Reader`, `Operator`; operator groups are assigned to the roles. The frontend requests an access token for that scope.
- **Alternative rejected:** keep the ID token (legacy). An ID token is meant for the client, not as API credential, and carries no app roles for the API.

### D2 – APIM
- One API, `subscription_required = false` (a browser cannot keep a subscription key), policies in `infra/policy/`:
  - API level: `cors` (frontend origin only), `validate-jwt` (openid-config of the tenant, audience = API client id, the `aud` of v2 access tokens), `rate-limit-by-key` on the token `oid`, `set-backend-service` to the HAProxy host. Roles are not checked by APIM: authorization has one owner, the service (`@PreAuthorize`, D4); APIM authenticates the caller so that the rate-limit key and the diagnostic `oid` come from a verified token;
  - SSE operation (`/api/events`): `forward-request buffer-response="false"` with a long timeout, `Cache-Control: no-cache`, `X-Accel-Buffering: no`;
  - diagnostic logs to Application Insights / Log Analytics with the `oid` extracted from the token (header-free: `context.Variables`): the `trace` policy is prepared but commented out until an APIM diagnostic for the API is configured.
- Rate limit values are configuration in `infra/env/*`; they are tuned by the performance test.

### D3 – No HAProxy allow-list
- The HAProxy route is internal and the service validates every token itself (D4), so a direct call without a valid Entra token gets 401. No source-IP allow-list is configured: it would add a per-environment CIDR to maintain without changing what a caller can do.
- **Alternative rejected:** `haproxy.org/allow-list` with the APIM egress CIDR. Redundant with in-service JWT validation, and a CIDR change would silently break the console.

### D4 – Spring Security resource server
- `spring-boot-starter-security-oauth2-resource-server`; `issuer-uri` and `audiences` from `sentinel.security.*`. The JWKS is fetched through Nimbus `JWKSourceBuilder` (cached, rate limited) with a `DefaultResourceRetriever` bounded by `sentinel.security.jwks-timeout`; `RestTemplate` is not used (deprecated for removal since Spring Framework 7.1, and the only alternative the Spring builder accepts).
- `SecurityFilterChain`: stateless, CSRF off (bearer tokens, no cookies), `/actuator/health/**`, `/actuator/info` and the OpenAPI document permitted, `/api/**` authenticated, everything else denied.
- `JwtAuthenticationConverter` maps `roles` to `ROLE_Reader` / `ROLE_Operator`; a `RoleHierarchy` makes `Operator` imply `Reader`.
- `@EnableMethodSecurity`; every controller method declares `@PreAuthorize("hasRole('Reader')")` or `hasRole('Operator')`. An ArchUnit-free check: an integration test fails if a `/api/**` handler has no `@PreAuthorize` (scan of `RequestMappingHandlerMapping`).
- 401/403 are written by an `AuthenticationEntryPoint` / `AccessDeniedHandler` producing the problem document (D5).
- **Alternative rejected:** decode only and trust APIM (legacy). The HAProxy route is reachable inside the network without APIM (D3); with roles enforced in code, a forged token must never pass.
- CORS is handled only by APIM: the template CORS configuration is removed. The browser only talks to the APIM host, and APIM answers the preflight itself; CORS on the backend too would be dead configuration or, if both layers add `Access-Control-Allow-Origin`, an invalid duplicated header.

### D5 – Errors
- One `@RestControllerAdvice` extending `ResponseEntityExceptionHandler`, producing Spring `ProblemDetail` with property `code`. Domain exceptions carry an `AppError` (HTTP status + code); validation errors map to `INVALID_REQUEST`; anything else to `INTERNAL_ERROR` logged at `ERROR` with stack trace.
- The template `ProblemJson` and `ErrorHandler` are replaced; `spring.mvc.problemdetails.enabled=true`.

### D6 – Correlation and logging
- A servlet filter (first in the chain) reads `X-Request-Id` or generates a UUID, puts `correlation_id` and `event_action` (method + best-matching path pattern) in MDC, returns the header, and writes the single request summary line (`event_outcome`, status, duration in `ctx_details`) at the end.
- OpenFeign: a global `RequestInterceptor` propagates `X-Request-Id`.
- `logback-spring.xml`: ECS encoder only, `service.name`/`service.version`/`service.environment` from build info and `APP_ENVIRONMENT`; MDC keys exported; Kusto/AAD SDK loggers set to `WARN` or `OFF`.
- `LoggingAspect` and `spring-boot-starter-aspectj` are removed (AGENTS.md forbids aspects logging arguments/results).

### D7 – Resilience support
- `@EnableResilientMethods` on a configuration class, so later changes can use `@Retryable` and `@ConcurrencyLimit` (bulkheads for ADX, Online DB, api-config).

### D8 – Dependencies and configuration
- Removed: `h2`, `modelmapper`, `spring-boot-starter-aspectj`, `spring-boot-devtools` (not needed in a containerized service), `commons-lang3` if unused.
- Removed until `02-observability-store`: `spring-boot-starter-data-jpa`. Without H2 it has no DataSource and the context cannot start; this change has no persistence, so JPA, the PostgreSQL driver and Testcontainers are introduced together by `02-observability-store`.
- Added: `spring-boot-starter-security-oauth2-resource-server` (includes Spring Security), `mapstruct` + `mapstruct-processor` (after Lombok, with `lombok-mapstruct-binding`), `wiremock-standalone` (test, JWKS stub for the security ITs), `spring-boot-starter-security-oauth2-resource-server-test` (test, includes `spring-security-test`), `maven-failsafe-plugin` for `*IT`.
- `application.properties` becomes `application.yaml`; new properties under `sentinel.*`; `cors.configuration` removed.

### D9 – Runtime
- Workload identity: the existing service account (`nodo-aux-workload-identity`) is used by later changes for Event Hubs, Blob checkpoints, Kusto and PostgreSQL Entra authentication; no connection-string secrets are added where an identity works.
- Helm: `minReplica`/`maxReplica` per environment, scale-down `cooldownPeriod` ≥ 300 s, `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75` (the JVM default is 25 % of the container limit, i.e. a 128 MiB heap on 512 MiB; 75 % leaves the rest for metaspace, code cache and thread stacks). PodDisruptionBudget `minAvailable: 1` and topology spread across nodes only in `uat` and `prod`.

## Risks / Trade-offs

- [Entra app roles not yet configured] → APIM and the service reject every call; the app registration is a prerequisite in the Migration Plan.
- [SSE through APIM time limits] → Heartbeat every 15 s (`06-live-updates`) and long `forward-request` timeout; reconnection already handled by the client.
- [Double JWT validation cost] → Signature check with cached JWKS is microseconds; negligible.

## Migration Plan

1. Entra: expose the API scope and app roles, assign groups (identity team).
2. Apply `infra/` for the environment (APIM API and policies).
3. Deploy the chart.
4. Frontend switches to the access token (frontend backlog). Until then the console cannot call the new backend; the legacy stays in place.
5. **Rollback:** redeploy the previous chart; APIM API can be detached from the product.

