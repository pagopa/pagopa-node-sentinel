package it.gov.pagopa.node.sentinel.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.gov.pagopa.node.sentinel.PostgresTestConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class MigrationIT {

  private static final String CHANGELOG = "classpath:db/changelog/db.changelog-master.yaml";
  private static final List<String> BASELINE_TABLES =
      List.of(
          "attempt",
          "attempt_transition",
          "ingestion_anomaly",
          "ingestion_inbox",
          "payment",
          "payment_transition",
          "recipient",
          "recipient_transition");

  @Autowired JdbcTemplate jdbc;
  @Autowired SpringLiquibase liquibase;
  @Autowired PartitionRepository partitions;

  @Test
  void shouldCreateAllBaselineTables_OK() {
    List<String> tables =
        jdbc.queryForList(
            """
            SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'observability' AND c.relkind IN ('r', 'p')
               AND NOT c.relispartition AND c.relname NOT LIKE 'databasechangelog%'
             ORDER BY 1
            """,
            String.class);
    assertEquals(BASELINE_TABLES, tables);
  }

  @Test
  void shouldHavePartitionsForTheNext7Days_OK() {
    assertTrue(partitions.findParentsNotCoveredUntil(Instant.now().plus(Duration.ofDays(7))).isEmpty());
  }

  @Test
  void shouldReportPartitionSetsNotCoveredFarAhead_KO() {
    assertEquals(
        4, partitions.findParentsNotCoveredUntil(Instant.now().plus(Duration.ofDays(30))).size());
  }

  @Test
  void shouldNotReapplyChangesetsOnRestart_OK() throws Exception {
    int before = count("databasechangelog");
    jdbc.update(
        "INSERT INTO observability.ingestion_anomaly (id, type, recorded_at) VALUES (-1, 'KEEP', now())");

    liquibase.afterPropertiesSet();

    assertEquals(before, count("databasechangelog"));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM observability.ingestion_anomaly WHERE id = -1", Integer.class));
  }

  @Test
  void shouldContainNoPlatformStatements_OK() throws IOException {
    Pattern forbidden =
        Pattern.compile(
            "CREATE\\s+SCHEMA|CREATE\\s+ROLE|\\bGRANT\\b|CREATE\\s+EXTENSION|\\bcron\\.",
            Pattern.CASE_INSENSITIVE);
    var resources =
        new PathMatchingResourcePatternResolver().getResources("classpath:db/changelog/**/*.sql");
    assertTrue(resources.length > 0);
    for (var resource : resources) {
      String sql = resource.getContentAsString(StandardCharsets.UTF_8).replaceAll("--[^\\n]*", "");
      assertFalse(forbidden.matcher(sql).find(), resource.getFilename());
    }
  }

  @Test
  void shouldHaveNoPayloadAmountOrDebtorColumn_OK() {
    List<String> columns =
        jdbc.queryForList(
            """
            SELECT table_name || '.' || column_name FROM information_schema.columns
             WHERE table_schema = 'observability'
               AND column_name ~* '(payload|receipt|body|amount|importo|debtor|debitore)'
            """,
            String.class);
    assertTrue(columns.isEmpty(), columns.toString());
  }

  @Test
  void shouldHaltWithoutPgPartman_KO() {
    var admin = PostgresTestConfiguration.start();
    var adminJdbc =
        new JdbcTemplate(
            new SimpleDriverDataSource(
                new org.postgresql.Driver(),
                admin.getJdbcUrl(),
                admin.getUsername(),
                admin.getPassword()));
    adminJdbc.execute("DROP DATABASE IF EXISTS nopartman");
    adminJdbc.execute("CREATE DATABASE nopartman OWNER observability");
    String url = admin.getJdbcUrl().replace("/" + admin.getDatabaseName(), "/nopartman");
    var target =
        new SimpleDriverDataSource(
            new org.postgresql.Driver(),
            url,
            PostgresTestConfiguration.ROLE,
            PostgresTestConfiguration.ROLE);
    new JdbcTemplate(target).execute("CREATE SCHEMA observability");

    var migration = new SpringLiquibase();
    migration.setDataSource(target);
    migration.setChangeLog(CHANGELOG);
    migration.setDefaultSchema("observability");
    migration.setResourceLoader(new DefaultResourceLoader());

    assertThrows(Exception.class, migration::afterPropertiesSet);
    assertEquals(
        0,
        new JdbcTemplate(target)
            .queryForObject(
                "SELECT count(*) FROM pg_tables WHERE schemaname = 'observability'"
                    + " AND tablename NOT LIKE 'databasechangelog%'",
                Integer.class));
  }

  private int count(String table) {
    return jdbc.queryForObject("SELECT count(*) FROM observability." + table, Integer.class);
  }
}



