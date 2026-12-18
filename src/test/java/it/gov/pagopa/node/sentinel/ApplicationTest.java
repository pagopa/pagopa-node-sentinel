package it.gov.pagopa.node.sentinel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ApplicationTest {

  @Test
  void contextLoads() {
    // check only if the context is loaded
    assertTrue(true);
  }
}
