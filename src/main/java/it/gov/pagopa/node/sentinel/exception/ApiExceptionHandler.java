package it.gov.pagopa.node.sentinel.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every exception raised while serving a request to an RFC 9457 problem document with the
 * extra {@code code} field. Unexpected failures never expose their message or stack trace.
 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  @ExceptionHandler(AppException.class)
  ResponseEntity<ProblemDetail> handleAppException(AppException ex) {
    log.debug("Rejected request with domain error", ex);
    return toResponse(Problems.of(ex.error(), ex.getMessage()));
  }

  @ExceptionHandler(ConstraintViolationException.class)
  ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
    log.debug("Rejected invalid request", ex);
    return toResponse(Problems.of(AppError.INVALID_REQUEST, ex.getMessage()));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
    log.debug("Rejected unauthenticated request", ex);
    return toResponse(Problems.of(AppError.UNAUTHORIZED, "Authentication required"));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
    log.debug("Rejected unauthorized request", ex);
    return toResponse(Problems.of(AppError.FORBIDDEN, "Access denied"));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
    log.error("Failed request with unexpected exception", ex);
    return toResponse(Problems.of(AppError.INTERNAL_ERROR, "Unexpected error"));
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(ex, body, headers, statusCode, request);
    if (response != null && response.getBody() instanceof ProblemDetail problem) {
      problem.setProperty(Problems.CODE, Problems.codeOf(statusCode));
    }
    return response;
  }

  private static ResponseEntity<ProblemDetail> toResponse(ProblemDetail problem) {
    return ResponseEntity.status(problem.getStatus()).body(problem);
  }
}

