# Tasks

## 1. Maintenances

- [ ] 1.1 Implement the apiconfig `RestClient` and the maintenance cache (design D1/D2), with tests using a mock server (load, stale refresh, never loaded → 503); verify they pass
- [ ] 1.2 Implement `GET /api/apiconfig/maintenances` (query parameters rejected, 7-day window), with web tests; verify they pass

## 2. Cache versions

- [ ] 2.1 Implement the nodo-monitoring and apiconfig-cache clients and the parallel aggregation (design D3), with tests for OK, UNCONFIGURED, UNAVAILABLE and timeout; verify they pass
- [ ] 2.2 Implement `GET /api/nodo-monitoring/cache/version`, with a web test; verify it passes and that no key appears in the logs

## 3. Deployment

- [ ] 3.1 Add the URLs, targets and subscription-key secrets to `helm/values-{dev,uat,prod}.yaml`; remove OpenFeign from `pom.xml` if unused; verify `helm template` and `mvn verify`

