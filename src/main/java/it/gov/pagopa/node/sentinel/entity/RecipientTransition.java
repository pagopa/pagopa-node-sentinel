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

/** State transition of a receipt recipient. */
@Entity
@Table(name = "recipient_transition")
@Getter
@Setter
@NoArgsConstructor
public class RecipientTransition extends Transition {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "recipient_transition_seq")
  @SequenceGenerator(
      name = "recipient_transition_seq",
      sequenceName = "recipient_transition_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "recipient_id", nullable = false)
  private Recipient recipient;
}

