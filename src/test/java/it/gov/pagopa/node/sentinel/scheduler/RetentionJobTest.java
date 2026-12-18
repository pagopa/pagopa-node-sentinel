package it.gov.pagopa.node.sentinel.scheduler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.gov.pagopa.node.sentinel.config.RetentionProperties;
import it.gov.pagopa.node.sentinel.service.RetentionService;
import it.gov.pagopa.node.sentinel.service.RetentionService.Step;
import java.time.Instant;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;

class RetentionJobTest {

  private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");

  private final RetentionService service = mock(RetentionService.class);
  private final RetentionJob job =
      new RetentionJob(service, new RetentionProperties(60, 2, "0 0 * * * *"));

  @Test
  void shouldRepeatFullBatchesUntilAShortOne_OK() {
    when(service.deleteBatch(any(), eq(NOW))).thenReturn(OptionalInt.of(0));
    when(service.deleteBatch(Step.ATTEMPTS, NOW))
        .thenReturn(OptionalInt.of(2), OptionalInt.of(2), OptionalInt.of(1));

    Map<Step, Integer> deleted = job.deleteExpired(NOW).orElseThrow();

    assertEquals(
        Map.of(Step.ATTEMPTS, 5, Step.RECIPIENTS, 0, Step.PAYMENTS, 0, Step.ANOMALIES, 0),
        deleted);
    verify(service, times(3)).deleteBatch(Step.ATTEMPTS, NOW);
  }

  @Test
  void shouldStopWhenAnotherInstanceHoldsTheLock_KO() {
    when(service.deleteBatch(any(), eq(NOW))).thenReturn(OptionalInt.empty());

    assertTrue(job.deleteExpired(NOW).isEmpty());
    verify(service, times(1)).deleteBatch(any(), any());
  }

  @Test
  void shouldLogAndSwallowFailures_KO() {
    when(service.deleteBatch(any(), any()))
        .thenThrow(new DataAccessResourceFailureException("database unreachable"));

    assertDoesNotThrow(job::run);
    assertTrue(MDC.getCopyOfContextMap() == null || MDC.getCopyOfContextMap().isEmpty());
  }

  @Test
  void shouldCompleteRunWithoutExpiredRows_OK() {
    when(service.deleteBatch(any(), any())).thenReturn(OptionalInt.of(0));

    assertDoesNotThrow(job::run);
    verify(service, times(4)).deleteBatch(any(), any());
  }
}

