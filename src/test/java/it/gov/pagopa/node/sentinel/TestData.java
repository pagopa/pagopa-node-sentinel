package it.gov.pagopa.node.sentinel;

import it.gov.pagopa.node.sentinel.entity.Attempt;
import it.gov.pagopa.node.sentinel.entity.AttemptTransition;
import it.gov.pagopa.node.sentinel.entity.IngestionAnomaly;
import it.gov.pagopa.node.sentinel.entity.Payment;
import it.gov.pagopa.node.sentinel.entity.PaymentTransition;
import it.gov.pagopa.node.sentinel.entity.Recipient;
import it.gov.pagopa.node.sentinel.entity.TimestampBasis;
import it.gov.pagopa.node.sentinel.entity.Transition;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Builders of unique test rows: tests share one database and never clean it. */
public final class TestData {

  private TestData() {}

  /**
   * @param digits number of digits
   * @return a random numeric string
   */
  public static String digits(int digits) {
    var sb = new StringBuilder(digits);
    for (int i = 0; i < digits; i++) {
      sb.append(ThreadLocalRandom.current().nextInt(10));
    }
    return sb.toString();
  }

  /** Payment with a random key, first seen at {@code firstSeenAt}. */
  public static Payment payment(Instant firstSeenAt) {
    var payment = new Payment();
    payment.setPaFiscalCode(digits(11));
    payment.setNoticeNumber(digits(18));
    payment.setFirstSeenAt(firstSeenAt);
    payment.setCurrentState("INSERTED");
    return payment;
  }

  /** Attempt of {@code payment} expiring at {@code expiresAt}. */
  public static Attempt attempt(Payment payment, Instant expiresAt) {
    var attempt = new Attempt();
    attempt.setPayment(payment);
    attempt.setAttemptId("att_" + UUID.randomUUID());
    attempt.setStartTimestampBasis(TimestampBasis.SOURCE_EVENT);
    attempt.setFirstSeenAt(payment.getFirstSeenAt());
    attempt.setExpiresAt(expiresAt);
    attempt.setCurrentState("PAYING");
    return attempt;
  }

  /** Recipient of {@code payment} expiring at {@code expiresAt}. */
  public static Recipient recipient(Payment payment, Instant expiresAt) {
    var recipient = new Recipient();
    recipient.setPayment(payment);
    recipient.setRecipientId("rcp_" + digits(16));
    recipient.setFirstSeenAt(payment.getFirstSeenAt());
    recipient.setExpiresAt(expiresAt);
    return recipient;
  }

  /** Transition of {@code payment} recorded now. */
  public static PaymentTransition paymentTransition(Payment payment, String state) {
    var transition = new PaymentTransition();
    transition.setPayment(payment);
    fill(transition, state);
    return transition;
  }

  /** Transition of {@code attempt} recorded now. */
  public static AttemptTransition attemptTransition(Attempt attempt, String state) {
    var transition = new AttemptTransition();
    transition.setAttempt(attempt);
    fill(transition, state);
    return transition;
  }

  /** Anomaly recorded at {@code recordedAt}. */
  public static IngestionAnomaly anomaly(Instant recordedAt) {
    var anomaly = new IngestionAnomaly();
    anomaly.setType("TEST");
    anomaly.setRecordedAt(recordedAt);
    return anomaly;
  }

  private static void fill(Transition transition, String state) {
    Instant now = Instant.now();
    transition.setState(state);
    transition.setTransitionAt(now);
    transition.setTimestampBasis(TimestampBasis.SOURCE_EVENT);
    transition.setRecordedAt(now);
  }
}



