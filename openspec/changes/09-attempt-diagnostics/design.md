# Design

## Context

- Requirements: `specs/attempt-diagnostics/spec.md`.
- Legacy sources:
  - `resources/CheckDbResource`, `service/DbCheckService`, `repository/OnlineDbCheckRepository`, `datasource/*` (registry, enable flags, readiness);
  - `resources/ReEventsResource`, and the 15 classes of `re/*` (Kusto source, KQL, cursors, limiter, time, telemetry privacy, OpenAPI filter).
- Legacy configuration: `snapshot.online.nodes.*.service-identifier`, `observability.re.*`.

## Decisions

### D1 – Online datasources
- Two plain `DataSource` beans (HikariCP, `readOnly=true`, connection init `SET default_transaction_read_only = on`), used through `JdbcTemplate` outside any transaction manager.
- Each bean is created only when `observability.online.ndp00X.enabled=true`.
- A small `OnlineRouter` maps the service identifier to its `JdbcTemplate`.
- The Online databases are **not** included in readiness. They are optional, so a down Online database must not take the console down.
- **Replaces:** the legacy `DatasourceRegistry`, `RequiresDatasource` and filter machinery. The observability DB is mandatory, so only the Online databases are optional.

### D2 – RE consultation on Kusto
- `kusto-data` client with service-principal credentials.
- A fixed, allowlisted KQL template with query parameters only (ported from `ReKql`):
  - filter on `insertedTimestamp` in the window (Europe/Rome wall clock, converted as in `ReTime`);
  - seek pagination on (`insertedTimestamp`, row id);
  - `ingestion_time()` watermark fixed at the first page.
- Limits use a `Semaphore(4)` and a fixed-window minute counter.
- The cursor is HMAC-signed and stateless. It holds attempt, window, scope, last key, watermark, issue time and the count of rows served so far.

### D3 – Gating and privacy
- A single flag, `observability.re.enabled=false`. The legacy approvals (schema, timezone, retention, ordering, watermark, personal data) become a pre-activation checklist in the README, to be confirmed during the Privacy Review.
- Logging categories of the Kusto and AAD SDKs are set to `OFF`.
- Request objects redact themselves in `toString`.

## Risks / Trade-offs

- [Personal data in decoded payloads] → Disabled by default; activation follows the Privacy Review (DR). Every consultation is audited (`operator-audit`).
- [Kusto source schema assumptions] → The checklist item "schema verified" must be confirmed before enabling. An integration test against a dev ADX table, if available, is recommended.

