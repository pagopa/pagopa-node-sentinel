# Tasks

## 1. Export

- [ ] 1.1 Add `micrometer-registry-prometheus`, expose `prometheus` on actuator with common tags, enable the `ServiceMonitor` on `/actuator/prometheus` in `helm/values-*.yaml` (design D1); verify an integration test reads `/actuator/prometheus` and `helm template` renders the monitor

## 2. Metrics

- [ ] 2.1 Record ingestion and FSM metrics from the batch result (design D2, D3); integration tests for lag/retrying on a failing partition and the `duplicate` outcome on redelivery
- [ ] 2.2 Record `sentinel.transitions` with entity, state and service identifier; integration test for a `PAYMENT_UNKNOWN` transition and a check that no series carries PA, NAV, token or attempt id
- [ ] 2.3 Add the scheduled gauges for unsequenced outbox and premade partition days, guarded by the sequencer lock; integration test with maintenance not run
- [ ] 2.4 Register SSE subscribers per scope and `@Timed` on overview section queries; integration tests for subscriber up/down and the presence of the section timers

## 3. Tracing

- [ ] 3.1 Add Micrometer tracing with the OpenTelemetry bridge and OTLP exporter, sampling property, `@Observed` on the ingestion batch (design D4); verify with an in-memory span exporter that a request and a batch produce spans and the request log line carries `trace.id`

