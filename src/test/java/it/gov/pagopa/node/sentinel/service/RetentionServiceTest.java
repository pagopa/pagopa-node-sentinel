package it.gov.pagopa.node.sentinel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import it.gov.pagopa.node.sentinel.config.RetentionProperties;
import it.gov.pagopa.node.sentinel.repository.AdvisoryLockRepository;
import it.gov.pagopa.node.sentinel.repository.AttemptRepository;
import it.gov.pagopa.node.sentinel.repository.IngestionAnomalyRepository;
import it.gov.pagopa.node.sentinel.repository.PaymentRepository;
import it.gov.pagopa.node.sentinel.repository.RecipientRepository;
import it.gov.pagopa.node.sentinel.service.RetentionService.Step;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RetentionServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
  private static final Instant CUTOFF = NOW.minus(Duration.ofDays(60));

  private final AdvisoryLockRepository locks = mock(AdvisoryLockRepository.class);
  private final AttemptRepository attempts = mock(AttemptRepository.class);
  private final RecipientRepository recipients = mock(RecipientRepository.class);
  private final PaymentRepository payments = mock(PaymentRepository.class);
  private final IngestionAnomalyRepository anomalies = mock(IngestionAnomalyRepository.class);
  private final RetentionService service =
      new RetentionService(
          locks,
          attempts,
          recipients,
          payments,
          anomalies,
          new RetentionProperties(60, 100, "0 0 * * * *"));

  @Test
  void shouldDeleteEachStepWithItsReferenceTime_OK() {
    when(locks.tryXactLock(RetentionService.LOCK_KEY)).thenReturn(true);
    when(attempts.deleteExpired(NOW, 100)).thenReturn(1);
    when(recipients.deleteExpired(NOW, 100)).thenReturn(2);
    when(payments.deleteChildlessFirstSeenBefore(CUTOFF, 100)).thenReturn(3);
    when(anomalies.deleteRecordedBefore(CUTOFF, 100)).thenReturn(4);

    assertEquals(1, service.deleteBatch(Step.ATTEMPTS, NOW).orElseThrow());
    assertEquals(2, service.deleteBatch(Step.RECIPIENTS, NOW).orElseThrow());
    assertEquals(3, service.deleteBatch(Step.PAYMENTS, NOW).orElseThrow());
    assertEquals(4, service.deleteBatch(Step.ANOMALIES, NOW).orElseThrow());
  }

  @Test
  void shouldDeleteNothingWhenLockIsHeldElsewhere_KO() {
    when(locks.tryXactLock(any(Long.class))).thenReturn(false);

    assertTrue(service.deleteBatch(Step.ATTEMPTS, NOW).isEmpty());
    verifyNoInteractions(attempts, recipients, payments, anomalies);
  }

  @Test
  void shouldReturnZeroWhenNothingExpired_OK() {
    when(locks.tryXactLock(RetentionService.LOCK_KEY)).thenReturn(true);
    when(attempts.deleteExpired(any(), anyInt())).thenReturn(0);

    assertEquals(0, service.deleteBatch(Step.ATTEMPTS, NOW).orElseThrow());
  }
}

