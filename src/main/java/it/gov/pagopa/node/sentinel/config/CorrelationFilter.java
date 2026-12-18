package it.gov.pagopa.node.sentinel.config;

import static it.gov.pagopa.node.sentinel.util.Constants.HEADER_REQUEST_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_CORRELATION_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_EVENT_ACTION;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_EVENT_OUTCOME;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * First filter of the chain: sets the correlation id (from {@code X-Request-Id} or generated) in
 * MDC and in the response, and writes the single summary line of the request.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationFilter extends OncePerRequestFilter {

  static final String UNMAPPED = "UNMAPPED";
  private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");
  private static final String CTX_STATUS = "ctx_details.status";
  private static final String CTX_DURATION = "ctx_details.duration_ms";
  private static final String CTX_PATH = "ctx_details.path";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    long start = System.nanoTime();
    String correlationId = correlationId(request.getHeader(HEADER_REQUEST_ID));
    MDC.put(MDC_CORRELATION_ID, correlationId);
    MDC.put(MDC_EVENT_ACTION, eventAction(request));
    response.setHeader(HEADER_REQUEST_ID, correlationId);
    try {
      chain.doFilter(request, response);
    } finally {
      logSummary(request, response, start);
      MDC.clear();
    }
  }

  /**
   * @param header value of {@code X-Request-Id}, possibly {@code null}
   * @return the header when it is a safe identifier, otherwise a new UUID
   */
  static String correlationId(String header) {
    return header != null && VALID_ID.matcher(header).matches()
        ? header
        : UUID.randomUUID().toString();
  }

  /**
   * @param request current request
   * @return method and path template, or {@link #UNMAPPED} when no handler matched yet
   */
  static String eventAction(HttpServletRequest request) {
    Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
    return request.getMethod() + " " + (pattern != null ? pattern : UNMAPPED);
  }

  private static void logSummary(
      HttpServletRequest request, HttpServletResponse response, long start) {
    int status = response.getStatus();
    MDC.put(MDC_EVENT_ACTION, eventAction(request));
    MDC.put(MDC_EVENT_OUTCOME, status < 400 ? "success" : "failure");
    MDC.put(CTX_STATUS, String.valueOf(status));
    MDC.put(CTX_DURATION, String.valueOf(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)));
    MDC.put(CTX_PATH, request.getRequestURI());
    if (request.getRequestURI().startsWith("/actuator")) {
      log.debug("Completed HTTP request");
    } else {
      log.info("Completed HTTP request");
    }
  }
}

