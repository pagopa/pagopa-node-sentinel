package it.gov.pagopa.node.sentinel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Fails when a {@code /api/**} handler does not declare its role with {@code @PreAuthorize}. */
class PreAuthorizeCoverageIT extends ApiIT {

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping mapping;

  @Test
  void shouldDeclarePreAuthorizeOnEveryApiHandler_OK() {
    List<Map.Entry<RequestMappingInfo, HandlerMethod>> apiHandlers =
        mapping.getHandlerMethods().entrySet().stream()
            .filter(e -> e.getKey().getPatternValues().stream().anyMatch(p -> p.startsWith("/api")))
            .toList();
    List<String> unprotected =
        apiHandlers.stream()
            .filter(e -> !hasPreAuthorize(e.getValue()))
            .map(e -> e.getValue().toString())
            .toList();

    assertFalse(apiHandlers.isEmpty(), "No /api handler found: the check would be vacuous");
    assertTrue(unprotected.isEmpty(), "Handlers without @PreAuthorize: " + unprotected);
  }

  private static boolean hasPreAuthorize(HandlerMethod handler) {
    return AnnotatedElementUtils.hasAnnotation(handler.getMethod(), PreAuthorize.class)
        || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), PreAuthorize.class);
  }
}

