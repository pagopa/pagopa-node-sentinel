package it.gov.pagopa.node.sentinel.config;

import static it.gov.pagopa.node.sentinel.util.Constants.HEADER_REQUEST_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_CORRELATION_ID;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Propagates the correlation id of the current work to every OpenFeign call. */
@Component
class CorrelationFeignInterceptor implements RequestInterceptor {

  @Override
  public void apply(RequestTemplate template) {
    String correlationId = MDC.get(MDC_CORRELATION_ID);
    if (correlationId != null) {
      template.header(HEADER_REQUEST_ID, correlationId);
    }
  }
}

