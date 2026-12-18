package it.gov.pagopa.node.sentinel;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class SecurityIT extends ApiIT {

  private static final String READ = "/api/probe/read";
  private static final String OPERATE = "/api/probe/operate";

  @Test
  void shouldAcceptValidReaderToken_OK() throws Exception {
    mvc.perform(get(READ).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid("Reader"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result").value("read"));
  }

  @Test
  void shouldRejectMissingToken_KO() throws Exception {
    mvc.perform(get(READ))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void shouldRejectBadSignature_KO() throws Exception {
    expectUnauthorized(TestTokens.forged("Reader"));
  }

  @Test
  void shouldRejectWrongAudience_KO() throws Exception {
    expectUnauthorized(TestTokens.withAudience("api://another-api", "Reader"));
  }

  @Test
  void shouldRejectWrongIssuer_KO() throws Exception {
    expectUnauthorized(TestTokens.withIssuer("https://sts.example.org/", "Reader"));
  }

  @Test
  void shouldRejectExpiredToken_KO() throws Exception {
    expectUnauthorized(TestTokens.expired("Reader"));
  }

  @Test
  void shouldRejectTokenWithoutRoles_KO() throws Exception {
    mvc.perform(get(READ).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid())))
        .andExpect(status().isForbidden())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void shouldRejectReaderOnOperatorEndpoint_KO() throws Exception {
    mvc.perform(post(OPERATE).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid("Reader"))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void shouldAllowOperatorOnOperatorEndpoint_OK() throws Exception {
    mvc.perform(
            post(OPERATE).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid("Operator"))))
        .andExpect(status().isOk());
  }

  @Test
  void shouldAllowOperatorOnReaderEndpoint_OK() throws Exception {
    mvc.perform(get(READ).header(HttpHeaders.AUTHORIZATION, bearer(TestTokens.valid("Operator"))))
        .andExpect(status().isOk());
  }

  @Test
  void shouldExposeHealthWithoutToken_OK() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
    mvc.perform(get("/actuator/info")).andExpect(status().isOk());
  }

  @Test
  void shouldExposeOpenApiWithoutToken_OK() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
  }

  @Test
  void shouldDenyPathsOutsideApi_KO() throws Exception {
    mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
  }

  private void expectUnauthorized(String token) throws Exception {
    mvc.perform(get(READ).header(HttpHeaders.AUTHORIZATION, bearer(token)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }
}

