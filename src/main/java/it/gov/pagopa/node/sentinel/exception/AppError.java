package it.gov.pagopa.node.sentinel.exception;

import org.springframework.http.HttpStatus;

/** Error codes returned in the {@code code} field of the problem responses. */
public enum AppError {
  INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request"),
  UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Unauthorized"),
  FORBIDDEN(HttpStatus.FORBIDDEN, "Forbidden"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");

  private final HttpStatus status;
  private final String title;

  AppError(HttpStatus status, String title) {
    this.status = status;
    this.title = title;
  }

  /**
   * @return HTTP status of the error
   */
  public HttpStatus status() {
    return status;
  }

  /**
   * @return short, human-readable summary of the error
   */
  public String title() {
    return title;
  }
}

