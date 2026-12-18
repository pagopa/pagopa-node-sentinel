# Proposal

## Why

When the console shows a suspicious state, operators need two point-in-time diagnostics on an attempt (DR use cases 9, 10):
- compare the projected state with what Nodo Online has persisted (**Check DB**);
- read the RE events of that attempt, with decoded SOAP payloads, from Data Explorer.

Both features exist in legacy, but they are spread over many classes (`re/` has 15) and controlled by six deployment-approval flags.

## What Changes

- `GET /api/attempts/{attemptId}/check-db`: read-only comparison of the attempt and logical states with the Nodo Online snapshot tables. The Online database is chosen from the attempt's service identifier (NDP001 or NDP004).
- `POST /api/attempts/{attemptId}/re-events`: a bounded consultation of RE events on Azure Data Explorer for the attempt (scope `ATTEMPT`) or its position (scope `POSITION`), with paging, time window of at most 24 h, rate limits and decoded payloads.
- RE consultation stays disabled by default (fail closed). It is enabled only after the Privacy Review.
- **Simplified:** the six `*-verified`/`*-approved` flags are replaced by a single `sentinel.re.enabled`. The verifications become a checklist in the README.

## Capabilities

### New Capabilities
- `attempt-diagnostics`: Check DB against Nodo Online and RE event consultation for an attempt.

### Modified Capabilities
- None.

## Impact

- Two read-only PostgreSQL datasources (Online NDP001, NDP004), each with its own enable flag.
- Dependencies: `com.microsoft.azure.kusto:kusto-data`, `azure-identity`.
- Helm env and Key Vault secrets for the Online datasources; Data Explorer reached with the workload identity (no secret).
- Audit of these actions is added by `operator-audit`.

