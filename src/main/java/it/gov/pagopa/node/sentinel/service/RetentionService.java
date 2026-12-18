package it.gov.pagopa.node.sentinel.service;

import it.gov.pagopa.node.sentinel.config.RetentionProperties;
import it.gov.pagopa.node.sentinel.repository.AdvisoryLockRepository;
import it.gov.pagopa.node.sentinel.repository.AttemptRepository;
import it.gov.pagopa.node.sentinel.repository.IngestionAnomalyRepository;
import it.gov.pagopa.node.sentinel.repository.PaymentRepository;
import it.gov.pagopa.node.sentinel.repository.RecipientRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.OptionalInt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Row retention: deletes one bounded batch per transaction, guarded by a transaction-level
 * advisory lock so that one instance at a time deletes. Transitions and inbox are retained by
 * partition drop ({@code pg_partman}).
 */
@Service
public class RetentionService {

  /** Advisory lock key of the retention job. */
  public static final long LOCK_KEY = 0x53454E54_52455431L;

  private final AdvisoryLockRepository locks;
  private final AttemptRepository attempts;
  private final RecipientRepository recipients;
  private final PaymentRepository payments;
  private final IngestionAnomalyRepository anomalies;
  private final RetentionProperties properties;

  /** Creates the service. */
  public RetentionService(
      AdvisoryLockRepository locks,
      AttemptRepository attempts,
      RecipientRepository recipients,
      PaymentRepository payments,
      IngestionAnomalyRepository anomalies,
      RetentionProperties properties) {
    this.locks = locks;
    this.attempts = attempts;
    this.recipients = recipients;
    this.payments = payments;
    this.anomalies = anomalies;
    this.properties = properties;
  }

  /** Retention steps, in execution order: children before their payment. */
  public enum Step {
    ATTEMPTS,
    RECIPIENTS,
    PAYMENTS,
    ANOMALIES
  }

  /**
   * Deletes one batch of expired rows of a step in its own transaction.
   *
   * @param step rows to delete
   * @param now reference time of the run
   * @return the number of deleted rows, or empty when another instance holds the lock
   */
  @Transactional
  public OptionalInt deleteBatch(Step step, Instant now) {
    if (!locks.tryXactLock(LOCK_KEY)) {
      return OptionalInt.empty();
    }
    int batchSize = properties.batchSize();
    Instant cutoff = now.minus(Duration.ofDays(properties.days()));
    return OptionalInt.of(
        switch (step) {
          case ATTEMPTS -> attempts.deleteExpired(now, batchSize);
          case RECIPIENTS -> recipients.deleteExpired(now, batchSize);
          case PAYMENTS -> payments.deleteChildlessFirstSeenBefore(cutoff, batchSize);
          case ANOMALIES -> anomalies.deleteRecordedBefore(cutoff, batchSize);
        });
  }
}


