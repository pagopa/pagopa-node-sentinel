package it.gov.pagopa.node.probe;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only endpoints under {@code /api}, outside the application package so that they are
 * registered only by the integration tests that import them.
 */
@RestController
@RequestMapping("/api/probe")
public class ProbeController {

  @PreAuthorize("hasRole('Reader')")
  @GetMapping("/read")
  public Map<String, String> read() {
    return Map.of("result", "read");
  }

  @PreAuthorize("hasRole('Operator')")
  @PostMapping("/operate")
  public Map<String, String> operate() {
    return Map.of("result", "operate");
  }

  @PreAuthorize("hasRole('Reader')")
  @GetMapping("/validate")
  public Map<String, Integer> validate(@RequestParam @Min(1) @Max(10) int n) {
    return Map.of("n", n);
  }

  @PreAuthorize("hasRole('Reader')")
  @GetMapping("/fail")
  public Map<String, String> fail() {
    throw new IllegalStateException("secret internal detail");
  }
}

