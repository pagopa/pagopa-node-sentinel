package it.gov.pagopa.node.sentinel.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import it.gov.pagopa.node.sentinel.PostgresTestConfiguration;
import it.gov.pagopa.node.sentinel.TestData;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Partition retention by {@code pg_partman}; maintenance is invoked directly (no pg_cron). */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class PartitionMaintenanceIT {

  private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMMdd");

  @Autowired JdbcTemplate jdbc;

  @Test
  void shouldDropTransitionPartition62DaysOld_OK() {
    String partition = createPartition("payment_transition", 62);
    assertNotNull(regclass(partition));

    runMaintenance("payment_transition");

    assertNull(regclass(partition));
  }

  @Test
  void shouldKeepTransitionPartition60DaysOld_OK() {
    String partition = createPartition("attempt_transition", 60);

    runMaintenance("attempt_transition");

    assertNotNull(regclass(partition));
  }

  @Test
  void shouldDropInboxPartition8DaysOldAndKeepRecentEntries_OK() {
    String old = createPartition("ingestion_inbox", 8);
    String key = TestData.digits(20);
    jdbc.update(
        """
        INSERT INTO observability.ingestion_inbox (enqueued_at, dedup_key, outcome, processed_at)
        VALUES (now() - interval '2 days', ?, 'APPLIED', now())
        """,
        key);

    runMaintenance("ingestion_inbox");

    assertNull(regclass(old));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM observability.ingestion_inbox WHERE dedup_key = ?",
            Integer.class,
            key));
  }

  private String createPartition(String table, int daysAgo) {
    LocalDate day = LocalDate.now(ZoneOffset.UTC).minusDays(daysAgo);
    jdbc.queryForObject(
        "SELECT partman.create_partition_time(?, ARRAY[?::timestamptz])",
        Boolean.class,
        "observability." + table,
        day.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
    return "observability." + table + "_p" + SUFFIX.format(day);
  }

  private void runMaintenance(String table) {
    jdbc.queryForList("SELECT partman.run_maintenance(?)", "observability." + table);
  }

  private String regclass(String name) {
    return jdbc.queryForObject("SELECT to_regclass(?)::text", String.class, name);
  }
}

