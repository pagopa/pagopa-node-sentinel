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

/** Logical state transition of a payment. */
@Entity
@Table(name = "payment_transition")
@Getter
@Setter
@NoArgsConstructor
public class PaymentTransition extends Transition {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "payment_transition_seq")
  @SequenceGenerator(
      name = "payment_transition_seq",
      sequenceName = "payment_transition_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false)
  private Payment payment;
}

