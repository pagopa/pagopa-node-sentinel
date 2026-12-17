# Proposal

## Why

DR use case 8 asks for the volume of SOAP/REST primitives by service and direction, and for the calls left unanswered within 10 s, so that slow or unreachable counterparts can be spotted. The legacy implementation works, but carries Quarkus/JTA-specific tuning (sweep lock, statement and transaction timeouts, H2 branches) and a creditor-visibility rule tied to the removed roles.

## What Changes

- Count every RE interface `REQ`/`RESP` pair, correlated by (`sessionId`, `tipoEvento`), in per-minute counters by service identifier, primitive, direction, PSP, channel and station.
- Flag a call as warning, exactly once, when its response arrives more than 10 s after the request, or does not arrive within 10 s. Keep the request attributes of each warning for a detail list.
- Expose `GET /api/overview/primitive-warnings`.
- Retention: counters and warnings 60 days; transient call rows 5 minutes. Inbox entries follow the common inbox retention.
- **Simplified:** counter deltas are summed per batch and upserted once per key.
- **Removed:** the creditor-restricted caller rule (no roles in this phase).
- **Simplified:** the sweeper uses `FOR UPDATE SKIP LOCKED` batches with no custom lock or transaction timeouts.

## Capabilities

### New Capabilities
- `primitive-monitoring`: counting of primitive calls, response-time warnings and their detail list.

### Modified Capabilities
- None.

## Impact

- Changeset `0003-primitive-monitoring.sql` (`primitive_call`, `primitive_count`, `primitive_warning`).
- Implements the `PrimitiveEventHandler` port of `re-ingestion`. The retention job of `observability-store` is extended to the new tables.
- New endpoint in the OpenAPI document.

