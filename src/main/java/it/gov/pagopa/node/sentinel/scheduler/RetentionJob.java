package it.gov.pagopa.node.sentinel.scheduler;

import static it.gov.pagopa.node.sentinel.util.Constants.MDC_CORRELATION_ID;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_EVENT_ACTION;
import static it.gov.pagopa.node.sentinel.util.Constants.MDC_EVENT_OUTCOME;

import it.gov.pagopa.node.sentinel.config.RetentionProperties;
import it.gov.pagopa.node.sentinel.service.RetentionService;
import it.gov.pagopa.node.sentinel.service.RetentionService.Step;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Hourly row retention: deletes expired rows step by step in committed batches until none remain.
 * A failure is logged and the next run resumes; it never stops the service.
 */
@Slf4j
@Component
class RetentionJob {

  static final String EVENT_ACTION = "retention-job";

  private final RetentionService retention;
  private final int batchSize;

  RetentionJob(RetentionService retention, RetentionProperties properties) {
    this.retention = retention;
    this.batchSize = properties.batchSize();
  }

  @Scheduled(cron = "${sentinel.retention.cron}")
  void run() {
    MDC.put(MDC_CORRELATION_ID, UUID.randomUUID().toString());
    MDC.put(MDC_EVENT_ACTION, EVENT_ACTION);
    try {
      Optional<Map<Step, Integer>> deleted = deleteExpired(Instant.now());
      MDC.put(MDC_EVENT_OUTCOME, "success");
      MDC.put("ctx_details.lock_acquired", String.valueOf(deleted.isPresent()));
      deleted.ifPresent(
          counts ->
              counts.forEach(
                  (step, count) ->
                      MDC.put(
                          "ctx_details.deleted_" + step.name().toLowerCase(Locale.ROOT),
                          String.valueOf(count))));
      log.info("Completed retention run");
    } catch (RuntimeException e) {
      MDC.put(MDC_EVENT_OUTCOME, "failure");
      log.error("Failed retention run", e);
    } finally {
      MDC.clear();
    }
  }

  /**
   * @param now reference time of the run
   * @return deleted rows per step, or empty when another instance holds the retention lock
   */
  Optional<Map<Step, Integer>> deleteExpired(Instant now) {
    Map<Step, Integer> deleted = new EnumMap<>(Step.class);
    for (Step step : Step.values()) {
      int total = 0;
      int count;
      do {
        OptionalInt batch = retention.deleteBatch(step, now);
        if (batch.isEmpty()) {
          return Optional.empty();
        }
        count = batch.getAsInt();
        total += count;
      } while (count >= batchSize);
      deleted.put(step, total);
    }
    return Optional.of(deleted);
  }
}

