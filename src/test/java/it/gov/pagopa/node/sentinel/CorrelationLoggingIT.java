package it.gov.pagopa.node.sentinel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import it.gov.pagopa.node.sentinel.util.Constants;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class CorrelationLoggingIT extends ApiIT {

  private static final String SUMMARY = "Completed HTTP request";
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void shouldPropagateRequestIdAndLogOneSummaryLine_OK(CapturedOutput output) throws Exception {
    String token = TestTokens.valid("Reader");
    String responseId =
        mvc.perform(
                get("/api/probe/read")
                    .header(Constants.HEADER_REQUEST_ID, "abc")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andReturn()
            .getResponse()
            .getHeader(Constants.HEADER_REQUEST_ID);

    assertEquals("abc", responseId);
    List<String> lines = summaryLines(output, "abc");
    assertEquals(1, lines.size());
    String line = lines.getFirst();
    assertFalse(line.contains(token));
    assertFalse(line.contains("Authorization"));
    Map<String, Object> fields = parse(line);
    assertTrue(((String) fields.get("@timestamp")).endsWith("Z"));
    assertEquals("pagopa-node-sentinel", fields.get("service.name"));
    assertNotNull(fields.get("service.version"));
    assertEquals("test", fields.get("service.environment"));
    assertEquals("GET /api/probe/read", fields.get("event_action"));
    assertEquals("success", fields.get("event_outcome"));
    assertEquals("INFO", fields.get("log.level"));
  }

  @Test
  void shouldGenerateRequestIdWhenMissing_OK(CapturedOutput output) throws Exception {
    String generated =
        mvc.perform(get("/api/probe/read"))
            .andReturn()
            .getResponse()
            .getHeader(Constants.HEADER_REQUEST_ID);

    assertNotNull(generated);
    UUID.fromString(generated);
    List<String> lines = summaryLines(output, generated);
    assertEquals(1, lines.size());
    assertEquals("failure", parse(lines.getFirst()).get("event_outcome"));
  }

  private static List<String> summaryLines(CapturedOutput output, String correlationId) {
    return output
        .getOut()
        .lines()
        .filter(l -> l.contains(SUMMARY))
        .filter(l -> l.contains("\"correlation_id\":\"" + correlationId + "\""))
        .toList();
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> parse(String line) {
    return json.readValue(line, Map.class);
  }
}

