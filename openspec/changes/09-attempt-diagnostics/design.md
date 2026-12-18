# Design

## Context

- Requirements: `specs/attempt-diagnostics/spec.md`.
- Legacy sources:
  - `resources/CheckDbResource`, `service/DbCheckService`, `repository/OnlineDbCheckRepository`, `datasource/*` (registry, enable flags, readiness);
  - `resources/ReEventsResource`, and the 15 classes of `re/*` (Kusto source, KQL, cursors, limiter, time, telemetry privacy, OpenAPI filter).
- Legacy configuration: `snapshot.online.nodes.*.service-identifier`, `sentinel.re.*`.

## Decisions

### D1 – Online datasources
- Two plain `DataSource` beans (HikariCP, `readOnly=true`, connection init `SET default_transaction_read_only = on` and `SET statement_timeout = '5s'`), used through `JdbcTemplate` outside any transaction manager. `JdbcTemplate` instead of JPA is the documented exception (decision 34): external schemas, no entities of ours, a second persistence unit would be pure overhead.
- The database user has `SELECT` grants only on the tables the check reads; credentials come from Key Vault (no workload identity on the Online databases).
- Each bean is created only when `sentinel.online.ndp00X.enabled=true`.
- A small `OnlineRouter` maps the service identifier to its `JdbcTemplate`.
- The Online databases are **not** included in readiness. They are optional, so a down Online database must not take the console down.
- **Replaces:** the legacy `DatasourceRegistry`, `RequiresDatasource` and filter machinery. The observability DB is mandatory, so only the Online databases are optional.

### D2 – RE consultation on Kusto
- `kusto-data` client authenticated with the pod workload identity (`DefaultAzureCredential`, viewer on the RE database); no service-principal secret.
- A fixed, allowlisted KQL template with query parameters only (ported from `ReKql`):
  - filter on `insertedTimestamp` in the window (Europe/Rome wall clock, converted as in `ReTime`);
  - seek pagination on (`insertedTimestamp`, row id);
  - `ingestion_time()` watermark fixed at the first page.
- Limits use `@ConcurrencyLimit(4)` on the Kusto call (Spring Framework bulkhead, `01-platform-hardening` D7) and a fixed-window minute counter; the Check DB call has its own `@ConcurrencyLimit`, so an ADX outage cannot affect Check DB and vice versa.
- The cursor is HMAC-signed and stateless. It holds attempt, window, scope, last key, watermark, issue time and the count of rows served so far.

### D3 – Gating and privacy
- Both endpoints require role `Operator`: Check DB reads the Nodo production database and RE events may carry personal data.
- A single flag, `sentinel.re.enabled=false`. The legacy approvals (schema, timezone, retention, ordering, watermark, personal data) become a pre-activation checklist in the README, to be confirmed during the Privacy Review.
- Logging categories of the Kusto and AAD SDKs are set to `OFF`.
- Request objects redact themselves in `toString`.

## Risks / Trade-offs

- [Personal data in decoded payloads] → Disabled by default; activation follows the Privacy Review (DR). Every consultation is audited (`operator-audit`).
- [Kusto source schema assumptions] → The checklist item "schema verified" must be confirmed before enabling. An integration test against a dev ADX table, if available, is recommended.

