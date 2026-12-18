package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.IngestionAnomaly;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ingestion anomalies. */
public interface IngestionAnomalyRepository extends JpaRepository<IngestionAnomaly, Long> {

  /**
   * Deletes up to {@code batchSize} anomalies recorded before {@code cutoff}.
   *
   * @return number of deleted anomalies
   */
  @Modifying
  @Query(
      value =
          """
          DELETE FROM observability.ingestion_anomaly WHERE id IN (
            SELECT id FROM observability.ingestion_anomaly WHERE recorded_at < :cutoff
             LIMIT :batchSize)
          """,
      nativeQuery = true)
  int deleteRecordedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}

