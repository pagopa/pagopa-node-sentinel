package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.Attempt;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Payment attempts. */
public interface AttemptRepository extends JpaRepository<Attempt, Long> {

  /**
   * @param attemptId public attempt id
   * @return the attempt with its transitions in append order
   */
  @EntityGraph(attributePaths = "transitions")
  Optional<Attempt> findWithTransitionsByAttemptId(String attemptId);

  /**
   * Deletes up to {@code batchSize} attempts expired at {@code now}; rows locked by ingestion are
   * skipped.
   *
   * @return number of deleted attempts
   */
  @Modifying
  @Query(
      value =
          """
          DELETE FROM observability.attempt WHERE id IN (
            SELECT id FROM observability.attempt WHERE expires_at < :now
             LIMIT :batchSize FOR UPDATE SKIP LOCKED)
          """,
      nativeQuery = true)
  int deleteExpired(@Param("now") Instant now, @Param("batchSize") int batchSize);
}

