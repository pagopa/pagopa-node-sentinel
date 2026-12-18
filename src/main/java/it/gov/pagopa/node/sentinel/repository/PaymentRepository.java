package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.Payment;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Logical payments. */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

  /**
   * @param paFiscalCode creditor fiscal code
   * @param noticeNumber notice number
   * @return the payment with its transitions in append order
   */
  @EntityGraph(attributePaths = "transitions")
  Optional<Payment> findWithTransitionsByPaFiscalCodeAndNoticeNumber(
      String paFiscalCode, String noticeNumber);

  /**
   * Deletes up to {@code batchSize} payments first seen before {@code cutoff} and left without
   * attempts and recipients; rows locked by ingestion are skipped.
   *
   * @return number of deleted payments
   */
  @Modifying
  @Query(
      value =
          """
          DELETE FROM observability.payment WHERE id IN (
            SELECT p.id FROM observability.payment p
             WHERE p.first_seen_at < :cutoff
               AND NOT EXISTS (SELECT 1 FROM observability.attempt a WHERE a.payment_id = p.id)
               AND NOT EXISTS (SELECT 1 FROM observability.recipient r WHERE r.payment_id = p.id)
             LIMIT :batchSize FOR UPDATE SKIP LOCKED)
          """,
      nativeQuery = true)
  int deleteChildlessFirstSeenBefore(
      @Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}

