package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** State transition of an attempt. */
@Entity
@Table(name = "attempt_transition")
@Getter
@Setter
@NoArgsConstructor
public class AttemptTransition extends Transition {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "attempt_transition_seq")
  @SequenceGenerator(
      name = "attempt_transition_seq",
      sequenceName = "attempt_transition_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "attempt_id", nullable = false)
  private Attempt attempt;
}

