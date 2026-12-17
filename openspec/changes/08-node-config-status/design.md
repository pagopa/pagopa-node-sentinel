# Design

## Context

- Requirements: `specs/node-config-status/spec.md`.
- Legacy sources:
  - `apiconfig/ApiConfigClient` (`GET /brokers/station-maintenances/aggregated?startDateTimeAfter&endDateTimeBefore`), `MaintenanceCache`, `MaintenanceConfig`, `StationMaintenanceList`;
  - `apiconfig/cache/ApiConfigCacheClient` (`GET /cache/id`, headers `X-Cache-Id`/`X-Cache-Version`/`X-Cache-Timestamp`);
  - `monitoring/NodoMonitoringClient` (`GET /monitoring/v1/cache/version`, header `X-Ndp-Target`), `MonitoringConfig`;
  - `service/NodoMonitoringService`.

## Decisions

### D1 – OpenFeign client per upstream
- One `@FeignClient` interface per upstream (apiconfig, nodo-monitoring, apiconfig-cache) in package `clients`, as required by the project coding guidelines.
- Per-client configuration (`spring.cloud.openfeign.client.config.<name>`): base URL, connect timeout 2 s, read timeouts of 20 s, 5 s and 5 s respectively.
- A `RequestInterceptor` per client sends `Ocp-Apim-Subscription-Key` (left out when the key is blank) and propagates `correlation_id`.
- An `ErrorDecoder` maps upstream failures to domain exceptions handled by the advice.

### D2 – Maintenance cache
- An `AtomicReference` holds the snapshot.
- Refresh triggers: `ApplicationReadyEvent`; `@Scheduled(cron = "0 0 0 * * *", zone = "Europe/Rome")`; lazy load on the first request when no load has succeeded yet.
- The window is set by `sentinel.maintenance.window-days=7`.

### D3 – Parallel cache-version calls
- The calls run on virtual threads (`Executors.newVirtualThreadPerTaskExecutor`), each bounded by `sentinel.monitoring.timeout=6s`.
- Bulkhead: the service methods calling api-config and nodo-monitoring carry `@ConcurrencyLimit` (Spring Framework, enabled in `01-platform-hardening` D7), so a slow upstream cannot pile up requests; both endpoints require role `Reader`.
- Nodes are configured as a list (`sentinel.monitoring.nodes[i].name|target|subscription-key`). Adding NDP002 later is then a configuration change only.

## Risks / Trade-offs

- [The API-Config payload changes] → The upstream DTO tolerates unknown fields; a contract test uses a recorded sample payload.

