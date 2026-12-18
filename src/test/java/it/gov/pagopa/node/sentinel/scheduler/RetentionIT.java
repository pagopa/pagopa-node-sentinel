package it.gov.pagopa.node.sentinel.scheduler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

import it.gov.pagopa.node.sentinel.PostgresTestConfiguration;
import it.gov.pagopa.node.sentinel.TestData;
import it.gov.pagopa.node.sentinel.entity.Attempt;
import it.gov.pagopa.node.sentinel.entity.Payment;
import it.gov.pagopa.node.sentinel.repository.AdvisoryLockRepository;
import it.gov.pagopa.node.sentinel.repository.AttemptRepository;
import it.gov.pagopa.node.sentinel.repository.IngestionAnomalyRepository;
import it.gov.pagopa.node.sentinel.repository.PaymentRepository;
import it.gov.pagopa.node.sentinel.repository.RecipientRepository;
import it.gov.pagopa.node.sentinel.service.RetentionService;
import it.gov.pagopa.node.sentinel.service.RetentionService.Step;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/** Retention with a batch size of 2, so that a handful of rows spans several batches. */
@SpringBootTest(properties = "sentinel.retention.batch-size=2")
@Import(PostgresTestConfiguration.class)
class RetentionIT {

  private static final Instant NOW = Instant.now();
  private static final Instant EXPIRED = NOW.minus(Duration.ofHours(1));
  private static final Instant VALID = NOW.plus(Duration.ofDays(30));
  private static final Instant OLD = NOW.minus(Duration.ofDays(61));

  @Autowired RetentionJob job;
  @Autowired RetentionService retention;
  @Autowired TransactionTemplate tx;
  @Autowired PaymentRepository payments;
  @Autowired RecipientRepository recipients;
  @Autowired IngestionAnomalyRepository anomalies;
  @Autowired AdvisoryLockRepository locks;
  @MockitoSpyBean AttemptRepository attempts;

  @Test
  void shouldDeleteExpiredAttemptAndKeepItsPaymentWithValidAttempt_OK() {
    Payment payment = payments.save(TestData.payment(OLD));
    Attempt expired = attempts.save(TestData.attempt(payment, EXPIRED));
    Attempt valid = attempts.save(TestData.attempt(payment, VALID));

    job.run();

    assertFalse(attempts.existsById(expired.getId()));
    assertTrue(attempts.existsById(valid.getId()));
    assertTrue(payments.existsById(payment.getId()));
  }

  @Test
  void shouldDeleteExpiredRecipient_OK() {
    Payment payment = payments.save(TestData.payment(NOW));
    var expired = recipients.save(TestData.recipient(payment, EXPIRED));
    var valid = recipients.save(TestData.recipient(payment, VALID));

    job.run();

    assertFalse(recipients.existsById(expired.getId()));
    assertTrue(recipients.existsById(valid.getId()));
  }

  @Test
  void shouldKeepRecentPaymentWithoutChildren_OK() {
    Payment recent = payments.save(TestData.payment(NOW.minus(Duration.ofHours(1))));

    job.run();

    assertTrue(payments.existsById(recent.getId()));
  }

  @Test
  void shouldDeleteOldPaymentWithoutChildren_OK() {
    Payment old = payments.save(TestData.payment(OLD));

    job.run();

    assertFalse(payments.existsById(old.getId()));
  }

  @Test
  void shouldDeleteOldAnomaliesOnly_OK() {
    var old = anomalies.save(TestData.anomaly(OLD));
    var recent = anomalies.save(TestData.anomaly(NOW));

    job.run();

    assertFalse(anomalies.existsById(old.getId()));
    assertTrue(anomalies.existsById(recent.getId()));
  }

  @Test
  void shouldDeleteBacklogInConsecutiveBatches_OK() {
    List<Attempt> backlog = expiredAttempts(5);

    job.run();

    backlog.forEach(a -> assertFalse(attempts.existsById(a.getId())));
  }

  @Test
  void shouldKeepCommittedBatchesAndResumeAfterFailure_KO() {
    List<Attempt> backlog = expiredAttempts(5);
    // the spy of a Spring Data proxy delegates through its default answer (no "real method")
    Answer<?> real = mockingDetails(attempts).getMockCreationSettings().getDefaultAnswer();
    doAnswer(real)
        .doThrow(new DataAccessResourceFailureException("database unreachable"))
        .when(attempts)
        .deleteExpired(any(), anyInt());

    assertDoesNotThrow(job::run);
    long remaining = backlog.stream().filter(a -> attempts.existsById(a.getId())).count();
    assertTrue(remaining > 0 && remaining < backlog.size(), "remaining " + remaining);

    doAnswer(real).when(attempts).deleteExpired(any(), anyInt());
    job.run();
    backlog.forEach(a -> assertFalse(attempts.existsById(a.getId())));
  }

  @Test
  void shouldNotDeleteWhileAnotherInstanceHoldsTheLock_OK() throws Exception {
    List<Attempt> backlog = expiredAttempts(1);
    var locked = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    Thread other =
        Thread.ofVirtual()
            .start(
                () ->
                    tx.executeWithoutResult(
                        s -> {
                          locks.tryXactLock(lockKey());
                          locked.countDown();
                          await(release);
                        }));
    try {
      assertTrue(locked.await(10, TimeUnit.SECONDS));

      assertTrue(retention.deleteBatch(Step.ATTEMPTS, Instant.now()).isEmpty());
      assertTrue(job.deleteExpired(Instant.now()).isEmpty());
      assertTrue(attempts.existsById(backlog.getFirst().getId()));
    } finally {
      release.countDown();
      other.join();
    }
    assertEquals(0, retention.deleteBatch(Step.ANOMALIES, OLD).orElseThrow());
  }

  private List<Attempt> expiredAttempts(int count) {
    Payment payment = payments.save(TestData.payment(NOW));
    return IntStream.range(0, count)
        .mapToObj(i -> attempts.save(TestData.attempt(payment, EXPIRED)))
        .toList();
  }

  private static long lockKey() {
    return RetentionService.LOCK_KEY;
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
    }
  }
}


