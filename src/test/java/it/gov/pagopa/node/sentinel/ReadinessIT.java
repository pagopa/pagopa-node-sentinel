package it.gov.pagopa.node.sentinel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import it.gov.pagopa.node.sentinel.repository.PartitionRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class ReadinessIT extends ApiIT {

  private static final String READINESS = "/actuator/health/readiness";

  @MockitoSpyBean PartitionRepository partitions;

  @Test
  void shouldBeReadyWithDatabaseAndPartitions_OK() throws Exception {
    mvc.perform(get(READINESS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components.db.status").value("UP"))
        .andExpect(jsonPath("$.components.partitions.status").value("UP"));
  }

  @Test
  void shouldNotBeReadyWhenTomorrowPartitionIsMissing_KO() throws Exception {
    doReturn(List.of("observability.ingestion_inbox"))
        .when(partitions)
        .findParentsNotCoveredUntil(any());

    mvc.perform(get(READINESS))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.components.partitions.status").value("DOWN"));
  }

  @Test
  void shouldKeepLivenessIndependentOfDatabase_OK() throws Exception {
    mvc.perform(get("/actuator/health/liveness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.components").doesNotExist());
  }
}

