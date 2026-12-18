package it.gov.pagopa.node.sentinel;

import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * PostgreSQL 16 with {@code pg_partman}, prepared like the platform pipeline ({@code
 * db/platform-init.sql}). One container per JVM is shared by every Spring test context; the
 * service connects as the role {@code observability}, not as the container superuser.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

  /** Login role and password created by the init script. */
  public static final String ROLE = "observability";

  private static PostgreSQLContainer postgres;

  @Bean
  JdbcConnectionDetails jdbcConnectionDetails() {
    String url = start().getJdbcUrl();
    return new JdbcConnectionDetails() {
      @Override
      public String getUsername() {
        return ROLE;
      }

      @Override
      public String getPassword() {
        return ROLE;
      }

      @Override
      public String getJdbcUrl() {
        return url;
      }
    };
  }

  /**
   * Starts the shared container on first use.
   *
   * @return the running container
   */
  public static synchronized PostgreSQLContainer start() {
    if (postgres == null) {
      String image =
          new ImageFromDockerfile("sentinel-postgres-partman", false)
              .withFileFromClasspath("Dockerfile", "db/Dockerfile")
              .get();
      postgres =
          new PostgreSQLContainer(
                  DockerImageName.parse(image).asCompatibleSubstituteFor("postgres"))
              .withCopyFileToContainer(
                  MountableFile.forClasspathResource("db/platform-init.sql"),
                  "/docker-entrypoint-initdb.d/platform-init.sql");
      postgres.start();
    }
    return postgres;
  }
}



