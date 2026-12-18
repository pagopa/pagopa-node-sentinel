package it.gov.pagopa.node.sentinel.config;

import static it.gov.pagopa.node.sentinel.util.Constants.HEADER_REQUEST_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_CORRELATION_ID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.FilterChain;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

class CorrelationFilterTest {

  private final CorrelationFilter filter = new CorrelationFilter();

  @Test
  void shouldReuseValidRequestId_OK() throws Exception {
    var request = new MockHttpServletRequest("GET", "/api/probe/read");
    request.addHeader(HEADER_REQUEST_ID, "abc");
    var response = new MockHttpServletResponse();
    var seen = new AtomicReference<String>();

    filter.doFilter(request, response, mdcCapturingChain(seen));

    assertEquals("abc", seen.get());
    assertEquals("abc", response.getHeader(HEADER_REQUEST_ID));
  }

  @Test
  void shouldGenerateRequestIdWhenMissing_OK() throws Exception {
    var response = new MockHttpServletResponse();
    var seen = new AtomicReference<String>();

    filter.doFilter(new MockHttpServletRequest("GET", "/api"), response, mdcCapturingChain(seen));

    assertDoesNotThrow(() -> UUID.fromString(seen.get()));
    assertEquals(seen.get(), response.getHeader(HEADER_REQUEST_ID));
  }

  @Test
  void shouldReplaceUnsafeRequestId_KO() {
    String id = CorrelationFilter.correlationId("abc\n{\"forged\":true}");

    assertNotEquals("abc\n{\"forged\":true}", id);
    assertDoesNotThrow(() -> UUID.fromString(id));
  }

  @Test
  void shouldClearMdcAfterRequest_OK() throws Exception {
    filter.doFilter(
        new MockHttpServletRequest("GET", "/api"),
        new MockHttpServletResponse(),
        (req, res) -> {});

    assertNull(MDC.get(MDC_CORRELATION_ID));
  }

  @Test
  void shouldUsePathTemplateAsEventAction_OK() {
    var request = new MockHttpServletRequest("GET", "/api/payments/123");
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/payments/{id}");

    assertEquals("GET /api/payments/{id}", CorrelationFilter.eventAction(request));
  }

  @Test
  void shouldMarkEventActionUnmappedWithoutHandler_KO() {
    var request = new MockHttpServletRequest("POST", "/unknown");

    assertEquals("POST UNMAPPED", CorrelationFilter.eventAction(request));
  }

  private static FilterChain mdcCapturingChain(AtomicReference<String> seen) {
    return (req, res) -> seen.set(MDC.get(MDC_CORRELATION_ID));
  }
}

