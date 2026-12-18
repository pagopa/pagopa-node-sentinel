# Spec Delta

## Purpose

Defines who can call the Nodo Sentinel API, how callers are authenticated and authorized, and the uniform shape of error responses.

## ADDED Requirements

### Requirement: Token validation
The service SHALL accept a request to `/api/**` only with a bearer Entra access token whose signature, issuer, audience and expiry are valid. Requests without a token or with an invalid token SHALL be rejected with HTTP 401, regardless of any validation done upstream.

#### Scenario: Valid token
- **WHEN** a request to `/api/**` carries a valid access token with role `Reader`
- **THEN** the request reaches the endpoint

#### Scenario: Missing token
- **WHEN** a request to `/api/**` has no `Authorization` header
- **THEN** the service returns HTTP 401 with a problem response of code `UNAUTHORIZED`

#### Scenario: Forged or expired token
- **WHEN** a request carries a token with an invalid signature, a wrong audience or an expired `exp`
- **THEN** the service returns HTTP 401

#### Scenario: Unprotected technical endpoints
- **WHEN** a client calls `/actuator/health/**`, `/actuator/info` or the OpenAPI document
- **THEN** no token is required

### Requirement: Roles
The service SHALL authorize every `/api/**` endpoint against the roles carried in the token `roles` claim: `Reader` for read endpoints, `Operator` for sensitive or operational actions. A caller with `Operator` SHALL also be allowed on `Reader` endpoints. The caller identity used by the service (audit, logs) SHALL come only from the validated token.

#### Scenario: Missing role
- **WHEN** a caller with a valid token but none of the roles calls a `Reader` endpoint
- **THEN** the service returns HTTP 403 with a problem response of code `FORBIDDEN`

#### Scenario: Reader on an Operator endpoint
- **WHEN** a caller with only `Reader` calls an `Operator` endpoint
- **THEN** the service returns HTTP 403

#### Scenario: Operator on a Reader endpoint
- **WHEN** a caller with `Operator` calls a `Reader` endpoint
- **THEN** the request reaches the endpoint

### Requirement: Error responses
Every error response of `/api/**` SHALL be an RFC 9457 problem document (`application/problem+json`) with `title`, `status`, `detail` and an extra `code` field; `type` is omitted when it is `about:blank`, as RFC 9457 allows. Unexpected failures SHALL return HTTP 500 with code `INTERNAL_ERROR` and SHALL NOT expose stack traces or internal messages.

#### Scenario: Validation error
- **WHEN** a request fails input validation
- **THEN** the service returns HTTP 400 with `Content-Type: application/problem+json` and code `INVALID_REQUEST`

#### Scenario: Unexpected failure
- **WHEN** an endpoint throws an unhandled exception
- **THEN** the service returns HTTP 500 with code `INTERNAL_ERROR` and no stack trace in the body

