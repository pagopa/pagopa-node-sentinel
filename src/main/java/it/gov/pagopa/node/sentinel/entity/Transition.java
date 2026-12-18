package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Columns shared by the transition tables. Rows are partitioned by day on {@code recordedAt}; their
 * order is the order of the sequence {@code id}.
 */
@MappedSuperclass
@Getter
@Setter
@NoArgsConstructor
public abstract class Transition {

  @Column(name = "state", nullable = false, length = 32)
  private String state;

  @Column(name = "transition_at")
  private Instant transitionAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "timestamp_basis", nullable = false, length = 16)
  private TimestampBasis timestampBasis;

  @Column(name = "application_trigger", length = 512)
  private String applicationTrigger;

  @Column(name = "recorded_at", nullable = false, updatable = false)
  private Instant recordedAt;
}

