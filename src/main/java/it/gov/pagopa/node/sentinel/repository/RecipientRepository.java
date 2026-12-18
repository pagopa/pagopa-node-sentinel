package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.Recipient;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Receipt recipients. */
public interface RecipientRepository extends JpaRepository<Recipient, Long> {

  /**
   * Deletes up to {@code batchSize} recipients expired at {@code now}; rows locked by ingestion
   * are skipped.
   *
   * @return number of deleted recipients
   */
  @Modifying
  @Query(
      value =
          """
          DELETE FROM observability.recipient WHERE id IN (
            SELECT id FROM observability.recipient WHERE expires_at < :now
             LIMIT :batchSize FOR UPDATE SKIP LOCKED)
          """,
      nativeQuery = true)
  int deleteExpired(@Param("now") Instant now, @Param("batchSize") int batchSize);
}

