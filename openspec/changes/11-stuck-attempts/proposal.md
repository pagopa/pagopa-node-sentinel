# Proposal

## Why

With the legacy window semantics (an entity is in the window if it started or has a dated non-`ANOMALY` transition in it), an attempt that stops receiving events, for example left in `PAYING` or `PAYMENT_UNKNOWN`, disappears from every recent window, although it is exactly the kind of signal an operator monitoring the Nodo must see. Lists without a window are no longer allowed (beyond 24 hours only exact key lookups), so these attempts would be reachable only by exact key.

## What Changes

- **NEW (not in legacy):** an indicator of attempts in a non-terminal state for longer than a configurable threshold, with a paginated list to open them.
- Computed on the raw projection through a partial index on non-terminal states, so the cost does not grow with the retention.
- To be explored (`openspec-explore`) before writing specs and design: thresholds per state, scope (global, per creditor, per PSP), placement in the overview, live updates, future alert compatibility (JSM).

## Capabilities

### New Capabilities

- `stuck-attempts`: detection and listing of attempts stuck in a non-terminal state.

### Modified Capabilities

- None.

## Impact

- New endpoint(s) under `/api` and a partial index on `attempt`; possible new overview section.
- Depends on `observability-store`, `re-ingestion` and `observability-query-api`.

## Inputs for exploration

- Frontend backlog: a "Needs attention" panel showing stuck attempts and unresolved states first.
- Candidate metric for future alerts: stuck attempts by state and Nodo instance (`07-self-monitoring`).
