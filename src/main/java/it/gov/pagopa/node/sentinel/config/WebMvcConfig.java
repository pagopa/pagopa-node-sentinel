package it.gov.pagopa.node.sentinel.config;

import static it.gov.pagopa.node.sentinel.util.Constants.MDC_EVENT_ACTION;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Refines {@code event_action} in MDC with the path template once the handler is known, so that
 * logs written while the request is served carry it.
 */
@Configuration
class WebMvcConfig implements WebMvcConfigurer {

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new EventActionInterceptor());
  }

  static final class EventActionInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(
        HttpServletRequest request, HttpServletResponse response, Object handler) {
      MDC.put(MDC_EVENT_ACTION, CorrelationFilter.eventAction(request));
      return true;
    }
  }
}

