package it.gov.pagopa.node.sentinel.util;

/** Header names and MDC keys shared across packages. */
public final class Constants {

  /** Correlation id header, read from the request and propagated to outbound calls. */
  public static final String HEADER_REQUEST_ID = "X-Request-Id";

  /** MDC key of the correlation id. */
  public static final String MDC_CORRELATION_ID = "correlation_id";

  /** MDC key of the entry point of the work (e.g. {@code GET /api/overview}). */
  public static final String MDC_EVENT_ACTION = "event_action";

  /** MDC key of the outcome of the work ({@code success} or {@code failure}). */
  public static final String MDC_EVENT_OUTCOME = "event_outcome";

  private Constants() {}
}

