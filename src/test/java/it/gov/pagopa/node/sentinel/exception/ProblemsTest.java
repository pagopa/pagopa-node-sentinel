package it.gov.pagopa.node.sentinel.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

class ProblemsTest {

  @Test
  void shouldBuildProblemWithCodeTitleAndDetail_OK() {
    var problem = Problems.of(AppError.FORBIDDEN, "Access denied");

    assertEquals(403, problem.getStatus());
    assertEquals("Forbidden", problem.getTitle());
    assertEquals("Access denied", problem.getDetail());
    assertEquals("FORBIDDEN", problem.getProperties().get(Problems.CODE));
  }

  @Test
  void shouldMapBadRequestToInvalidRequest_OK() {
    assertEquals("INVALID_REQUEST", Problems.codeOf(HttpStatus.BAD_REQUEST));
  }

  @Test
  void shouldMapUnknownStatusToInternalError_KO() {
    assertEquals("INTERNAL_ERROR", Problems.codeOf(HttpStatusCode.valueOf(599)));
  }
}

