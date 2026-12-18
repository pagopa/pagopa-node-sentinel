package it.gov.pagopa.node.sentinel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import it.gov.pagopa.node.sentinel.repository.PartitionRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;
import org.springframework.dao.DataAccessResourceFailureException;

class PartitionsHealthIndicatorTest {

  private final PartitionRepository partitions = mock(PartitionRepository.class);
  private final PartitionsHealthIndicator indicator = new PartitionsHealthIndicator(partitions);

  @Test
  void shouldBeUpWhenEveryPartitionSetIsCovered_OK() {
    when(partitions.findParentsNotCoveredUntil(any())).thenReturn(List.of());

    assertEquals(Status.UP, indicator.health().getStatus());
  }

  @Test
  void shouldBeDownWhenAPartitionSetIsNotCovered_KO() {
    when(partitions.findParentsNotCoveredUntil(any()))
        .thenReturn(List.of("observability.payment_transition"));

    var health = indicator.health();

    assertEquals(Status.DOWN, health.getStatus());
    assertEquals(List.of("observability.payment_transition"), health.getDetails().get("notCovered"));
  }

  @Test
  void shouldPropagateDatabaseFailure_KO() {
    when(partitions.findParentsNotCoveredUntil(any()))
        .thenThrow(new DataAccessResourceFailureException("down"));

    // the actuator turns an exception of an indicator into DOWN
    assertThrows(DataAccessResourceFailureException.class, indicator::health);
  }
}

