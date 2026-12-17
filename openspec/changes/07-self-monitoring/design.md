# Design

## Context

- See proposal.md. Requirements: `specs/self-monitoring/spec.md`. Rules: `AGENTS.md` (low-cardinality metrics, `@Timed`/`@Observed` declarative).
- The legacy chart already had a `ServiceMonitor` and `OTEL_ENDPOINT` (`otel-collector.elastic-system`); the legacy code recorded almost no metric.
- Alerting (JSM) is out of scope; it will be built on these metrics.

## Goals / Non-Goals

**Goals:** the few signals that tell whether ingestion keeps up, whether live updates flow, whether storage maintenance runs, and how unresolved states evolve.

**Non-Goals:** alert rules and dashboards (later), per-PA or per-PSP metrics (high cardinality; the console covers them).

## Decisions

### D1 – Export
- `micrometer-registry-prometheus`; `management.endpoints.web.exposure.include` adds `prometheus`. The `ServiceMonitor` scrapes `/actuator/prometheus` on the pod port; APIM does not publish `/actuator/**`.
- Common tags: `application`, `environment`.
- **Alternative rejected:** OTLP metrics push. The cluster already scrapes Prometheus; one path is enough.

### D2 – Metric names and tags

| Metric | Type | Tags |
|---|---|---|
| `sentinel.ingestion.lag` | gauge (s) | `partition` |
| `sentinel.ingestion.events` | counter | `outcome` |
| `sentinel.ingestion.batch` | timer | `result` |
| `sentinel.ingestion.retries` | counter | – |
| `sentinel.ingestion.retrying` | gauge (0/1) | `partition` |
| `sentinel.fsm.anomalies` | counter | `type` |
| `sentinel.outbox.unsequenced` | gauge | – |
| `sentinel.sse.subscribers` | gauge | `scope` |
| `sentinel.partitions.premade.days` | gauge | `table` |
| `sentinel.overview.section` | timer | `section` |
| `sentinel.transitions` | counter | `entity`, `state`, `service_identifier` |

- `partition` values are bounded by the Event Hubs partition count; `state` by the FSM; `service_identifier` by configuration.
- Counters are incremented once per batch with the batch totals (no per-event overhead on the hot path).

### D3 – Recording points
- Ingestion and FSM metrics: in the batch service of `03-re-ingestion`, after commit, from the batch result record.
- `sentinel.outbox.unsequenced` and `sentinel.partitions.premade.days`: gauges refreshed by a scheduled read every 30 s, by the instance that holds the sequencer lock (one value cluster-wide), with native queries bounded to the current partitions.
- SSE gauge: the hub of `06-live-updates` registers/unregisters subscribers.
- Overview sections: `@Timed` on the section query methods of `05-observability-query-api`.

### D4 – Tracing
- Micrometer tracing with the OpenTelemetry bridge and OTLP exporter to `OTEL_ENDPOINT`; sampling `sentinel.tracing.sampling` (default 0.1 in prod, 1.0 elsewhere).
- Ingestion batches are observed with `@Observed` on the batch method (one span per batch, never per event).
- The ECS encoder writes `trace.id` / `span.id` from MDC.

## Risks / Trade-offs

- [Gauge queries add database load] → Every 30 s, on one instance, on indexed or partition-bounded queries.
- [Transition counter reset on restart] → Prometheus `rate()` handles counter resets; absolute values are not used.
- [Sampling hides a slow request] → Request summary logs carry duration for every request; traces are for drill-down.

