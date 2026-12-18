# Proposal

## Why

The service is still the microservice template: the backend can be reached through HAProxy without passing APIM, the legacy only decoded the JWT without validating it, errors and logs do not follow the organization standards, and the template carries dependencies the project guidelines (`AGENTS.md`) exclude. Every later change builds on these foundations, so they come first.

## What Changes

- **Ingress through APIM:** APIM API and policies (CORS, `validate-jwt`, rate limit by caller, diagnostic logs with the caller `oid`, SSE operation without buffering); the service validates the token itself, so no network allow-list is needed on the HAProxy route.
- **Authentication and authorization in the service:** Spring Security OAuth2 resource server validates the Entra access token (signature, issuer, audience, expiry) and maps the `roles` claim to the roles `Reader` and `Operator`; every `/api/**` endpoint requires one of them.
- **Errors:** RFC 9457 `application/problem+json` with a `code` field, from one `@RestControllerAdvice`.
- **Logging:** OER milestone-driven structured logging (ECS JSON, `correlation_id`, `event_action`, `event_outcome`); the template `LoggingAspect`, which logs method arguments and results, is removed.
- **Resilience support:** Spring Framework `@Retryable` / `@ConcurrencyLimit` enabled for later changes.
- **Dependencies:** remove ModelMapper and H2; add MapStruct, Spring Security resource server, WireMock and Failsafe for `*IT` tests; keep OpenFeign (Testcontainers comes with persistence in `02-observability-store`).
- **Runtime:** workload identity, Helm autoscaling with stable minimum replicas and slow scale-down, PodDisruptionBudget, container-aware JVM memory; configuration in `application.yaml` with prefix `sentinel.*`.

## Capabilities

### New Capabilities
- `api-access`: authentication of callers, roles and authorization of the `/api/**` endpoints, uniform error responses.

### Modified Capabilities
- `service-platform`: API published on APIM; structured logging and correlation id on every request.

## Impact

- Code: `config`, `exception`, `controller` packages of the skeleton; `pom.xml`; `application.yaml`; `logback-spring.xml`.
- Infrastructure: `infra/` APIM Terraform and policies, `helm/values-*.yaml`.
- Prerequisites outside the repository: Entra app registration exposing the API scope and the app roles `Reader` / `Operator`, assignment of operator groups.
- Frontend: must request an access token for the API scope (frontend backlog).

