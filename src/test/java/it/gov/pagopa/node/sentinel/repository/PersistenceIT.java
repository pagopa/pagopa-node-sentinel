package it.gov.pagopa.node.sentinel.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.gov.pagopa.node.sentinel.PostgresTestConfiguration;
import it.gov.pagopa.node.sentinel.TestData;
import it.gov.pagopa.node.sentinel.entity.Attempt;
import it.gov.pagopa.node.sentinel.entity.InboxEntry;
import it.gov.pagopa.node.sentinel.entity.Payment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(PostgresTestConfiguration.class)
class PersistenceIT {

  @Autowired EntityManager em;
  @Autowired EntityManagerFactory emf;
  @Autowired TransactionTemplate tx;
  @Autowired JdbcTemplate jdbc;
  @Autowired PaymentRepository payments;
  @Autowired AttemptRepository attempts;

  @Test
  void shouldInsert200TransitionsInBatches_OK() {
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    Payment payment = TestData.payment(Instant.now());
    stats.clear();

    tx.executeWithoutResult(
        s -> {
          em.persist(payment);
          for (int i = 0; i < 200; i++) {
            em.persist(TestData.paymentTransition(payment, "S" + i));
          }
        });

    assertEquals(
        200,
        jdbc.queryForObject(
            "SELECT count(*) FROM observability.payment_transition WHERE payment_id = ?",
            Integer.class,
            payment.getId()));
    // 201 inserts and a few sequence calls: without batching there would be one statement each
    assertTrue(
        stats.getPrepareStatementCount() < 20,
        "Prepared statements: " + stats.getPrepareStatementCount());
  }

  @Test
  void shouldRejectDuplicatePaymentKey_KO() {
    Payment first = payments.saveAndFlush(TestData.payment(Instant.now()));
    Payment duplicate = TestData.payment(Instant.now());
    duplicate.setPaFiscalCode(first.getPaFiscalCode());
    duplicate.setNoticeNumber(first.getNoticeNumber());

    assertThrows(DataIntegrityViolationException.class, () -> payments.saveAndFlush(duplicate));
  }

  @Test
  void shouldAcceptSameDedupKeyAtAnotherEnqueuedTime_OK() {
    Instant enqueued = Instant.now().truncatedTo(ChronoUnit.MICROS);
    String key = TestData.digits(20);
    tx.executeWithoutResult(s -> em.persist(inbox(enqueued, key)));
    tx.executeWithoutResult(s -> em.persist(inbox(enqueued.minusSeconds(60), key)));

    assertEquals(
        2,
        jdbc.queryForObject(
            "SELECT count(*) FROM observability.ingestion_inbox WHERE dedup_key = ?",
            Integer.class,
            key));
  }

  @Test
  void shouldRejectDuplicateInboxKey_KO() {
    Instant enqueued = Instant.now().truncatedTo(ChronoUnit.MICROS);
    String key = TestData.digits(20);
    tx.executeWithoutResult(s -> em.persist(inbox(enqueued, key)));

    assertThrows(
        DataIntegrityViolationException.class,
        () -> tx.executeWithoutResult(s -> em.persist(inbox(enqueued, key))));
  }

  @Test
  void shouldReadTransitionsInAppendOrder_OK() {
    Payment payment = TestData.payment(Instant.now());
    List<String> states = List.of("INSERTED", "PAYING", "PAID", "NOTICE_GENERATED", "NOTICE_SENT");
    tx.executeWithoutResult(
        s -> {
          em.persist(payment);
          states.forEach(state -> em.persist(TestData.paymentTransition(payment, state)));
        });

    Payment read =
        payments
            .findWithTransitionsByPaFiscalCodeAndNoticeNumber(
                payment.getPaFiscalCode(), payment.getNoticeNumber())
            .orElseThrow();

    assertEquals(states, read.getTransitions().stream().map(t -> t.getState()).toList());
  }

  @Test
  void shouldHideTransitionsOfRemovedOwner_OK() {
    Payment payment = TestData.payment(Instant.now());
    Attempt attempt = TestData.attempt(payment, Instant.now().plus(60, ChronoUnit.DAYS));
    tx.executeWithoutResult(
        s -> {
          em.persist(payment);
          em.persist(TestData.paymentTransition(payment, "INSERTED"));
          em.persist(attempt);
          em.persist(TestData.attemptTransition(attempt, "PAYING"));
        });

    payments.deleteById(payment.getId());

    assertTrue(
        payments
            .findWithTransitionsByPaFiscalCodeAndNoticeNumber(
                payment.getPaFiscalCode(), payment.getNoticeNumber())
            .isEmpty());
    assertTrue(attempts.findWithTransitionsByAttemptId(attempt.getAttemptId()).isEmpty());
  }

  private static InboxEntry inbox(Instant enqueuedAt, String key) {
    var entry = new InboxEntry();
    entry.setKey(new InboxEntry.Key(enqueuedAt, key));
    entry.setOutcome("APPLIED");
    entry.setProcessedAt(Instant.now());
    return entry;
  }
}

