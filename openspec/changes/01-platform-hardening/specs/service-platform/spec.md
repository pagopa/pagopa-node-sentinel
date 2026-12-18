# Spec Delta

## ADDED Requirements

### Requirement: API published on APIM
The service API SHALL be published on APIM, which enforces CORS for the frontend origin only, validates the caller access token before forwarding, limits the request rate per caller, records diagnostic logs with the caller object id, and forwards the Server-Sent Events operation without buffering. Roles are enforced by the service, not by APIM.

#### Scenario: Unauthenticated request at the gateway
- **WHEN** a request without a valid access token reaches the APIM API
- **THEN** APIM returns HTTP 401 and does not forward it

#### Scenario: Rate limit exceeded
- **WHEN** a caller exceeds the configured request rate
- **THEN** APIM returns HTTP 429

#### Scenario: Streaming not buffered
- **WHEN** a client opens the SSE stream through APIM
- **THEN** events are delivered as they are produced, without waiting for the response to end

### Requirement: Structured logging and correlation
Every log line SHALL be single-line ECS JSON with UTC `@timestamp`, `service.name`, `service.version` and `service.environment`. Every request SHALL carry a correlation id, taken from the `X-Request-Id` header or generated, returned in the response header, logged as `correlation_id` and propagated to outbound HTTP calls. Each request SHALL produce one summary log line with `event_action` and `event_outcome`; logs SHALL never contain tokens, method arguments or response bodies.

#### Scenario: Correlation id propagated
- **WHEN** a request arrives with `X-Request-Id: abc`
- **THEN** every log line of that request carries `correlation_id=abc` and the response carries `X-Request-Id: abc`

#### Scenario: Correlation id generated
- **WHEN** a request arrives without `X-Request-Id`
- **THEN** the service generates one, logs it and returns it in the response

#### Scenario: Request summary
- **WHEN** a request to `/api/**` completes
- **THEN** exactly one `INFO` line records `event_action` (method and path template) and `event_outcome`, without the `Authorization` header

