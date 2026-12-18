# AGENTS.md – Nodo Sentinel

Project rules for humans and agents.

## Context

- Real-time monitoring console backend for the pagoPA Node (re-engineering of the legacy `observability` service).
- Work is planned as OpenSpec changes under `openspec/changes/`, numbered by delivery order (`01-…`, `02-…`). Implement one change at a time, in numeric order, ticking `tasks.md`.
- If the implementation must deviate from a change, update its artifacts first (`design.md`, specs), then the code.

## General rules (agent behaviour)

- Think before acting. Read existing files before writing code.
- Be concise in output but thorough in reasoning.
- Prefer editing to rewriting whole files.
- Do not re-read files you have already read.
- No sycophantic openers or closing fluff.
- Avoid parallel change on the same file, they will overwrite each other. If you need to change a file that is already being changed, wait for the other change to be merged first.
- Be careful that your changes do not get overwritten by the editor, check that your changes are on disk.
- At the end of LOG.md, create a work in progress log, where you note what you already did, what is missing. Always update LOG.md at the end, following the template. Always include the name of the model used, version included.

## Repository Layout

- `.github/workflows`: GitHub Actions
- `.github/PULL_REQUEST_TEMPLATE.md`: Pull request description template
- `helm`: Helm values and Chart
- `infra`: Terraform resources for openapi application on Azure APIM
- `integration-test`: end-to-end tests against a deployed environment, written with Cucumber
- `openapi`: generated Openapi files
- `openspec`: OpenSpec specs and changes
- `performance-test`: Performance test folder
- `src`: service sources, unit tests and integration tests

## Commit messages and Pull Requests

- Commit messages follow Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`), in English, imperative mood.
- Every pull request must:
  - follow the template at `.github/PULL_REQUEST_TEMPLATE.md`
  - be written in english
  - concise

## Coding guidelines

### General

- Less is more: the smallest design that satisfies the spec. No speculative abstractions, no unused template code.
- A new dependency must be motivated in the `design.md` of the change that introduces it.
- Code, comments, docs, commit messages and OpenSpec artifacts in English.

### Stack

- Java 25, Spring Boot 4, Spring MVC on virtual threads, PostgreSQL 16, Liquibase (run by the dedicated GitHub Action, never at startup).
- HTTP clients: OpenFeign. Cache: Caffeine. No H2.

### Structure

- Package under `it.gov.pagopa.node.sentinel`: 
  - `client` -> external HTTP clients (OpenFeign)
  - `config` -> Spring configuration classes
  - `controller` -> REST controllers
  - `consumer` -> Event Hub consumers
  - `entity` -> JPA entities
  - `domain` -> domain logic (rules, FSMs, validators)
  - `exception` -> domain exceptions
  - `mapper` -> MapStruct mappers
  - `repository` -> Spring Data repositories
  - `model` -> data records (API DTOs, events, deltas)
  - `scheduler` -> scheduled jobs
  - `service` -> service layer
  - `sse` -> Server-Sent Events endpoints
  - `util` -> stateless technical helpers with no business meaning (business rules go in `domain`)
- Package-private by default; `public` only for what another package needs.
- Interfaces only where there is more than one implementation or an external boundary (OpenFeign clients, ports such as `PrimitiveEventHandler`); services are concrete classes.
- `domain` classes do no I/O and depend on no repository, client or service. Stateless rules are `final` classes with static methods; logic with precomputed state or configuration (e.g. FSM graphs, freshness thresholds) is a singleton `@Component` whose constructor takes only configuration records. Services orchestrate (transaction, repositories, logging) and delegate decisions to `domain`.
- Injection via constructor; no field injection, no `@Autowired` on constructors.

### Java style

- `google-java-format` (pre-commit hook).
- Records for DTOs, events, deltas and configuration properties; sealed interfaces for closed hierarchies.
- Immutable objects by default; no `null` collections; `Optional` only as a return type.
- Mapping with MapStruct (compile-time generated); no reflection-based mappers (ModelMapper is removed).
- Lombok: keep it only for JPA entities and `@Slf4j`
- Do not introduce code smells, the project is checked by SonarCloud on every PR.
- Avoid code duplication; if it is unavoidable, justify it in the `design.md` of the change that introduces it.
- Follow SOLID principles; avoid God classes and God methods; keep methods short (≤ 30 lines) and focused on a single responsibility.
- Javadoc for public classes and methods; no JavaDoc for private methods or trivial getters/setters.

### Cross-cutting concerns

- Cross-cutting concerns stay out of business code and are declarative: transactions (`@Transactional`), authorization (`@PreAuthorize`), validation (`@Validated`), caching (`@Cacheable`), metrics (`@Timed` / `@Observed`), retries and concurrency limits (`@Retryable`, `@ConcurrencyLimit`), correlation id (servlet filter, OpenFeign `RequestInterceptor`), error mapping (`@RestControllerAdvice`).
- Prefer the Spring annotation when one exists; a custom aspect only for a concern Spring does not cover, kept generic and tested.
- Annotations work through proxies: they are ignored on self-invocation and on private methods.
- Milestone logs are not a cross-cutting concern: they carry business context and stay explicit in services.

### Persistence

- Spring Data JPA by default. SQL that JPQL cannot express (aggregations, window functions, `ON CONFLICT` upserts, advisory locks) goes in native `@Query` methods of the repositories, returning records or interface projections. Never build SQL by string concatenation.
- The schema changes only through Liquibase changesets; the service runs with `ddl-auto=validate` and `open-in-view=false`.
- Ids use `SEQUENCE` with `allocationSize` equal to the sequence `INCREMENT BY`; never `IDENTITY` (it disables insert batching). Hibernate JDBC batching is on.
- Associations are `LAZY`; load what a use case needs with fetch joins or entity graphs, never through N+1 lazy loading.
- Entities never leave the service layer: they are mapped to records with MapStruct.
- Short transactions in the service layer; `@Transactional(readOnly = true)` for reads; never call external systems inside a transaction.
- Jobs that must run on one instance take a transaction-level advisory lock (`pg_try_advisory_xact_lock`).
- Queries on partitioned tables always bound the partition key, so that partitions are pruned.

### API

- The OpenAPI document is generated by springdoc and committed under `openapi/`; regenerate it in the same commit as the API change.
- Errors: RFC 9457 `application/problem+json` with an extra `code` field, built in one `@RestControllerAdvice`.
- Strict validation: Bean Validation on inputs; unknown query parameters rejected.
- Pagination: stateless keyset cursors.
- Authorization: every `/api/**` endpoint declares its role with `@PreAuthorize` (`Reader` for reads, `Operator` for sensitive or operational actions). The caller identity and roles come only from the JWT validated by Spring Security in this application (OAuth2 resource server: signature, issuer, audience; `roles` claim mapped to authorities), never from request parameters or unverified headers.

### Security and privacy

- Never log JWTs, RE payloads, Check DB results or personal data. No generic aspect logging method arguments or results.
- No secrets in the repository; prefer workload identity, otherwise environment variables from Key Vault.
- External databases are accessed read-only.

### Logging (organization standard, milestone-driven)

- Format: single-line structured JSON via SLF4J and the ECS encoder. `@timestamp` in ISO 8601 UTC with milliseconds and `Z`; every line carries `service.name`, `service.version`, `service.environment`.
- Fields:
  - `correlation_id`: taken from the request (or generated at the entry point), kept in MDC and propagated to outbound calls;
  - `event_action`: entry point of the work, e.g. `GET /api/overview`, `re-ingestion-batch`, `retention-job`;
  - `event_outcome`: `success` or `failure`;
  - business ids that are searched globally as top-level `ctx_*` fields (`ctx_pa_fiscal_code`, `ctx_notice_number`, `ctx_payment_token`, `ctx_attempt_id`);
  - volatile context in the `ctx_details` object (`dependency`, `path`, `batch_size`, `retry_count`, `cache_hit`);
  - on failure: `error.type`, `error.message`, `error.stack_trace`.
- The message is a static string describing a completed fact, in the past tense (`Processed ingestion batch`, not `Processing batch`). Variable data goes in fields, never concatenated into the message.
- `INFO` only for milestones: one summary log at the end of each I/O interaction (database, Event Hubs, HTTP upstream) with its outcome, and application lifecycle events. Never start/end pairs for the same operation.
- Granularity: one `INFO` per request or per ingestion batch, never per RE event (~3.5k ev/s at peak).
- In-memory steps (validation, parsing, FSM resolution) log at `DEBUG` only; `DEBUG`/`TRACE` are off in `prod`.
- `ERROR`: blocking failures (database unreachable, unhandled exception), always with the structured stack trace. `WARN`: unexpected but handled situations (batch retried successfully, deprecated configuration).

### Metrics and resilience

- Micrometer metrics with low-cardinality tags only (never PA, NAV, token, attempt id).
- Every outbound call has a timeout; diagnostic upstreams (ADX, Online DB, api-config) are isolated by a bulkhead so their outage affects only their endpoints.
- Domain exceptions are mapped by the advice; never swallow an exception.

### Configuration

- `@ConfigurationProperties` records, `@Validated`, prefix `sentinel.*`, defaults in `application.yaml`, environment values in `helm/values-*.yaml`.

### Tests

- JUnit 5 with `org.junit.jupiter.api.Assertions`.
- Integration tests (`*IT`, run by `mvn verify`) use Testcontainers PostgreSQL with `pg_partman` (Docker needed); OpenFeign clients are covered by integration tests against WireMock. End-to-end tests live in `integration-test/` (Cucumber).
- Unit tests for every public method, with at least one success and one failure case.
- Unit test should be minimal, fast and deterministic; no Spring context, no Testcontainers, no WireMock.
- Unit tests should not mock the class under test, only collaborators (Mockito).
- Logic ported from legacy starts from its tests, ported unchanged as characterization tests (e.g. FSM).
- Every endpoint has an integration test covering success, validation errors and authorization.
- Test names describe behaviour: `shouldRejectWindowLongerThan24h_KO` with _OK/_KO suffixes for success/failure cases.
- Coverage threshold (JaCoCo / Sonar quality gate): 80% on new code.