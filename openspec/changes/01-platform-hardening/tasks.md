# Tasks

## 1. Dependencies and configuration

- [x] 1.1 Update `pom.xml` per design D8 (remove H2, data-jpa, ModelMapper, aspectj starter, devtools; add `spring-boot-starter-security-oauth2-resource-server`, MapStruct with `lombok-mapstruct-binding`, WireMock, `spring-boot-starter-security-oauth2-resource-server-test`, Failsafe for `*IT`); verify `mvn -B verify` compiles and the existing tests pass
- [x] 1.2 Convert `application.properties` and `application-local.properties` to YAML, remove `cors.configuration` and the template CORS setup, add `sentinel.security.*`; verify the application starts with the `local` profile and `/actuator/health` returns 200

## 2. Errors

- [x] 2.1 Replace `ErrorHandler`/`ProblemJson` with a `@RestControllerAdvice` producing `ProblemDetail` with `code` (design D5); unit tests for each mapping (`_OK`/`_KO`) and an integration test asserting `application/problem+json` for 400 and 500 without stack trace

## 3. Authentication and authorization

- [x] 3.1 Configure the resource server, role mapping, role hierarchy and `SecurityFilterChain` (design D4); integration tests with signed test tokens (WireMock JWKS) for valid token, missing token, bad signature, wrong audience, expired token, missing role, Reader on Operator, Operator on Reader, unprotected actuator
- [x] 3.2 Add the integration test that fails when a `/api/**` handler lacks `@PreAuthorize`; verify it fails on a probe controller without annotation and passes after adding it

## 4. Logging and correlation

- [x] 4.1 Remove `LoggingAspect`; add the correlation filter with the request summary line and the OpenFeign `RequestInterceptor` (design D6); integration tests for header propagation, generated id and exactly one summary line without `Authorization`
- [x] 4.2 Update `logback-spring.xml` (ECS fields, MDC export, SDK loggers); verify with a test appender that a log line is single-line JSON with `@timestamp` ending in `Z`, `service.*` and `correlation_id`

## 5. Resilience support

- [x] 5.1 Enable `@EnableResilientMethods` (design D7); verify with a unit-level Spring test that a `@ConcurrencyLimit(1)` method rejects or queues a second concurrent call as configured

## 6. Infrastructure and deployment

- [x] 6.1 Complete `infra/04_apim_api.tf` (display name, path, `subscription_required = false`) and the policies in `infra/policy/` (API policy, SSE operation policy) per design D2; verify `terraform validate` and `terraform plan` for dev
- [x] 6.2 Add `minReplica`/`maxReplica` per environment, scale-down cooldown and `JAVA_TOOL_OPTIONS` to `helm/values-{dev,uat,prod}.yaml`, PDB and topology spread only to `uat` and `prod` (design D3, D9); verify `helm template` renders them for every environment
- [x] 6.3 Regenerate `openapi/openapi.json` with the bearer security scheme; document prerequisites (Entra roles) in `README.md`; verify `OpenApiGenerationTest` passes

