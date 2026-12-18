package it.gov.pagopa.node.sentinel.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds RFC 9457 problem documents with the extra {@code code} field. */
public final class Problems {

  /** Name of the extra property holding the error code. */
  public static final String CODE = "code";

  private Problems() {}

  /**
   * @param error error to report
   * @param detail human-readable explanation of this occurrence
   * @return the problem document
   */
  public static ProblemDetail of(AppError error, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(error.status(), detail);
    problem.setTitle(error.title());
    problem.setProperty(CODE, error.name());
    return problem;
  }

  /**
   * @param status HTTP status of a framework error
   * @return {@code INVALID_REQUEST} for 400, otherwise the name of the HTTP status
   */
  public static String codeOf(HttpStatusCode status) {
    if (status.value() == HttpStatus.BAD_REQUEST.value()) {
      return AppError.INVALID_REQUEST.name();
    }
    HttpStatus resolved = HttpStatus.resolve(status.value());
    return resolved != null ? resolved.name() : AppError.INTERNAL_ERROR.name();
  }
}
