package it.gov.pagopa.node.sentinel.config;

import it.gov.pagopa.node.sentinel.repository.PartitionRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Readiness contributor {@code partitions}: {@code DOWN} when a daily partition set of the schema
 * does not cover the next 2 days, because an insert without partition would block ingestion.
 */
@Component
class PartitionsHealthIndicator implements HealthIndicator {

  static final Duration HORIZON = Duration.ofDays(2);

  private final PartitionRepository partitions;

  PartitionsHealthIndicator(PartitionRepository partitions) {
    this.partitions = partitions;
  }

  @Override
  public Health health() {
    List<String> missing = partitions.findParentsNotCoveredUntil(Instant.now().plus(HORIZON));
    return missing.isEmpty()
        ? Health.up().build()
        : Health.down().withDetail("notCovered", missing).build();
  }
}

