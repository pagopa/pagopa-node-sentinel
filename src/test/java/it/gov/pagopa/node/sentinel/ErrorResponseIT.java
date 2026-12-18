package it.gov.pagopa.node.sentinel;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ErrorResponseIT extends ApiIT {

  @Test
  void shouldReturnProblemForConstraintViolation_KO() throws Exception {
    expectProblem(perform("/api/probe/validate?n=0"), 400, "INVALID_REQUEST");
  }

  @Test
  void shouldReturnProblemForMissingParameter_KO() throws Exception {
    expectProblem(perform("/api/probe/validate"), 400, "INVALID_REQUEST");
  }

  @Test
  void shouldReturnProblemForTypeMismatch_KO() throws Exception {
    expectProblem(perform("/api/probe/validate?n=abc"), 400, "INVALID_REQUEST");
  }

  @Test
  void shouldHideInternalDetailsOnUnexpectedFailure_KO() throws Exception {
    expectProblem(perform("/api/probe/fail"), 500, "INTERNAL_ERROR")
        .andExpect(content().string(not(containsString("secret internal detail"))))
        .andExpect(content().string(not(containsString("IllegalStateException"))))
        .andExpect(content().string(not(containsString("trace"))));
  }

  @Test
  void shouldAcceptValidParameter_OK() throws Exception {
    perform("/api/probe/validate?n=5").andExpect(status().isOk()).andExpect(jsonPath("$.n").value(5));
  }

  private ResultActions perform(String uri) throws Exception {
    return mvc.perform(
        get(uri).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid("Reader"))));
  }

  private static ResultActions expectProblem(ResultActions actions, int status, String code)
      throws Exception {
    return actions
        .andExpect(status().is(status))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").doesNotExist())
        .andExpect(jsonPath("$.title").exists())
        .andExpect(jsonPath("$.status").value(status))
        .andExpect(jsonPath("$.detail").exists())
        .andExpect(jsonPath("$.code").value(code));
  }
}

