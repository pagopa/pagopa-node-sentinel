# Design

## Context

- Requirements: `specs/node-config-status/spec.md`.
- Legacy sources:
  - `apiconfig/ApiConfigClient` (`GET /brokers/station-maintenances/aggregated?startDateTimeAfter&endDateTimeBefore`), `MaintenanceCache`, `MaintenanceConfig`, `StationMaintenanceList`;
  - `apiconfig/cache/ApiConfigCacheClient` (`GET /cache/id`, headers `X-Cache-Id`/`X-Cache-Version`/`X-Cache-Timestamp`);
  - `monitoring/NodoMonitoringClient` (`GET /monitoring/v1/cache/version`, header `X-Ndp-Target`), `MonitoringConfig`;
  - `service/NodoMonitoringService`.

## Decisions

### D1 – Spring `RestClient` per upstream
- One client per upstream (apiconfig, nodo-monitoring, apiconfig-cache), with a base URL, connect timeout 2 s and read timeouts of 20 s, 5 s and 5 s respectively.
- Each client sends `Ocp-Apim-Subscription-Key`, and leaves the header out when the key is blank.
- **Alternative rejected:** OpenFeign, which is in the template pom. `RestClient` is built in, which keeps the dependencies lighter. OpenFeign is removed if nothing else uses it.

### D2 – Maintenance cache
- An `AtomicReference` holds the snapshot.
- Refresh triggers: `ApplicationReadyEvent`; `@Scheduled(cron = "0 0 0 * * *", zone = "Europe/Rome")`; lazy load on the first request when no load has succeeded yet.
- The window is set by `observability.maintenance.window-days=7`.

### D3 – Parallel cache-version calls
- The calls run on virtual threads (`Executors.newVirtualThreadPerTaskExecutor`), each bounded by `observability.monitoring.timeout=6s`.
- Nodes are configured as a list (`observability.monitoring.nodes[i].name|target|subscription-key`). Adding NDP002 later is then a configuration change only.

## Risks / Trade-offs

- [The API-Config payload changes] → The upstream DTO tolerates unknown fields; a contract test uses a recorded sample payload.

