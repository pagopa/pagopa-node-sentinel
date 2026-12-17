# Proposal

## Why

DR use case 11 asks operators to see scheduled station maintenances and the state of the Nodo instances: the configuration cache version loaded by NDP001 and NDP004 compared with the API-Config cache. The legacy service implements both. Its maintenance window is inconsistent: the API summary says 7 days, the configuration default is 365.

## What Changes

- `GET /api/apiconfig/maintenances`: scheduled station maintenances read from API-Config through APIM. They are cached in memory, refreshed at startup and every midnight (Europe/Rome), and on a failed refresh the previous data is served flagged `stale`.
- **FIX:** the maintenance window is 7 days, configurable, and the API documents it.
- `GET /api/nodo-monitoring/cache/version`: cache version of every configured Nodo instance (through APIM, `X-Ndp-Target`) and of API-Config cache, queried in parallel with timeouts, each with outcome `OK`, `UNCONFIGURED` or `UNAVAILABLE`.

## Capabilities

### New Capabilities
- `node-config-status`: scheduled maintenances and Nodo instance cache versions from external sources.

### Modified Capabilities
- None.

## Impact

- HTTP clients (Spring `RestClient`) for apiconfig, nodo-monitoring and apiconfig-cache.
- Helm env: `APICONFIG_URL`, `NODO_MONITORING_URL`, `APICONFIG_CACHE_URL`, the NDP targets; secrets for the subscription keys.
- No database change.

