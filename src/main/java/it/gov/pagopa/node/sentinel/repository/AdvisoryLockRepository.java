package it.gov.pagopa.node.sentinel.repository;

import it.gov.pagopa.node.sentinel.entity.Payment;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * PostgreSQL advisory locks that let one instance at a time run a job. The domain type is only
 * required by Spring Data; no entity is read.
 */
public interface AdvisoryLockRepository extends Repository<Payment, Long> {

  /**
   * Tries to take a transaction-level advisory lock, released by commit or rollback.
   *
   * @param key lock key
   * @return {@code true} when the lock was taken
   */
  @Query(value = "SELECT pg_try_advisory_xact_lock(:key)", nativeQuery = true)
  boolean tryXactLock(@Param("key") long key);
}

