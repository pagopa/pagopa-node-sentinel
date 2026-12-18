package it.gov.pagopa.node.sentinel.config;

import static it.gov.pagopa.node.sentinel.util.Constants.HEADER_REQUEST_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_CORRELATION_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import feign.RequestTemplate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class CorrelationFeignInterceptorTest {

  private final CorrelationFeignInterceptor interceptor = new CorrelationFeignInterceptor();

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void shouldPropagateCorrelationId_OK() {
    MDC.put(MDC_CORRELATION_ID, "abc");
    var template = new RequestTemplate();

    interceptor.apply(template);

    assertEquals(List.of("abc"), List.copyOf(template.headers().get(HEADER_REQUEST_ID)));
  }

  @Test
  void shouldNotAddHeaderWithoutCorrelationId_KO() {
    var template = new RequestTemplate();

    interceptor.apply(template);

    assertFalse(template.headers().containsKey(HEADER_REQUEST_ID));
  }
}

