package it.gov.pagopa.node.sentinel.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import jakarta.validation.ConstraintViolationException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.context.request.ServletWebRequest;

class ApiExceptionHandlerTest {

  private final ApiExceptionHandler handler = new ApiExceptionHandler();

  @Test
  void shouldMapAppExceptionToItsError_OK() {
    var response =
        handler.handleAppException(new AppException(AppError.INVALID_REQUEST, "bad window"));

    assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    assertEquals("bad window", response.getBody().getDetail());
  }

  @Test
  void shouldMapConstraintViolationToInvalidRequest_KO() {
    var response =
        handler.handleConstraintViolation(new ConstraintViolationException("n: too small", Set.of()));

    assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
  }

  @Test
  void shouldMapAuthenticationFailureToUnauthorized_KO() {
    var response = handler.handleAuthentication(new BadCredentialsException("invalid token"));

    assertProblem(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
  }

  @Test
  void shouldMapAccessDeniedToForbidden_KO() {
    var response = handler.handleAccessDenied(new AuthorizationDeniedException("denied"));

    assertProblem(response, HttpStatus.FORBIDDEN, "FORBIDDEN");
  }

  @Test
  void shouldHideMessageOfUnexpectedException_KO() {
    var response = handler.handleUnexpected(new IllegalStateException("secret internal detail"));

    assertProblem(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
    assertFalse(response.getBody().getDetail().contains("secret"));
  }

  @Test
  void shouldAddInvalidRequestCodeToFrameworkBadRequest_KO() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(
            new MissingServletRequestParameterException("n", "int"), webRequest());

    assertNotNull(response);
    ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
    assertEquals("INVALID_REQUEST", problem.getProperties().get(Problems.CODE));
  }

  @Test
  void shouldAddStatusNameCodeToOtherFrameworkErrors_KO() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(new HttpRequestMethodNotSupportedException("PATCH"), webRequest());

    assertNotNull(response);
    ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
    assertEquals("METHOD_NOT_ALLOWED", problem.getProperties().get(Problems.CODE));
  }

  private static ServletWebRequest webRequest() {
    return new ServletWebRequest(new MockHttpServletRequest("GET", "/api/probe"));
  }

  private static void assertProblem(
      ResponseEntity<ProblemDetail> response, HttpStatus status, String code) {
    assertEquals(status, response.getStatusCode());
    ProblemDetail problem = response.getBody();
    assertNotNull(problem);
    assertEquals(status.value(), problem.getStatus());
    assertNotNull(problem.getTitle());
    assertEquals(code, problem.getProperties().get(Problems.CODE));
  }
}

