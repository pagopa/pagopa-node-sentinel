package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.Payment;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Daily partitions managed by {@code pg_partman}. The domain type is only required by Spring Data;
 * no entity is read.
 */
public interface PartitionRepository extends Repository<Payment, Long> {

  /**
   * @param until instant that the last partition of each set must cover
   * @return the {@code observability} partition sets whose last partition ends before {@code
   *     until}, or that have no partition
   */
  @Query(
      value =
          """
          SELECT c.parent_table FROM partman.part_config c
          LEFT JOIN LATERAL (
            SELECT p.partition_schemaname || '.' || p.partition_tablename AS child
              FROM partman.show_partitions(c.parent_table, 'DESC') p LIMIT 1) last ON true
          LEFT JOIN LATERAL partman.show_partition_info(
            last.child, p_parent_table := c.parent_table) i ON true
          WHERE c.parent_table LIKE 'observability.%'
            AND (i.child_end_time IS NULL OR i.child_end_time < :until)
          ORDER BY c.parent_table
          """,
      nativeQuery = true)
  List<String> findParentsNotCoveredUntil(@Param("until") Instant until);
}

