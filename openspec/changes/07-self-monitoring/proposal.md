# Proposal

## Why

The legacy service exposed almost no metrics: ingestion lag, stuck partitions, outbox backlog and the business signal the DR asks for (early detection of `PAYMENT_UNKNOWN` concentrations) were visible only by opening the console. Alerting towards JSM is planned later and needs these signals as metrics first.

## What Changes

- Prometheus metrics endpoint scraped by the cluster `ServiceMonitor`, not published on APIM.
- Technical metrics: ingestion lag and throughput per Event Hubs partition, batch duration and retries, FSM anomalies by type, unsequenced outbox rows, SSE subscribers by scope, premade partition days, overview query latency per section.
- Business metric: state transitions by entity, state and Nodo instance (low cardinality), the base for future alerts.
- Distributed tracing exported to the existing OpenTelemetry collector; `trace.id` in log lines.

## Capabilities

### New Capabilities
- `self-monitoring`: metrics and traces that describe the health of the service and of the monitored payment flow.

### Modified Capabilities
- None.

## Impact

- Code: metric recording in the ingestion, primitive, live-updates and query services (`03`–`06`); a metrics configuration class.
- Dependencies: `micrometer-registry-prometheus`, Micrometer tracing with the OpenTelemetry bridge and OTLP exporter.
- Helm: `ServiceMonitor` on `/actuator/prometheus`, `OTEL_ENDPOINT`.
- Depends on `03-re-ingestion`, `04-primitive-monitoring`, `05-observability-query-api`, `06-live-updates`.

