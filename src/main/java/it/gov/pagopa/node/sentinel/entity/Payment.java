package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Logical payment, unique by (creditor fiscal code, notice number). */
@Entity
@Table(name = "payment")
@Getter
@Setter
@NoArgsConstructor
public class Payment {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "payment_seq")
  @SequenceGenerator(name = "payment_seq", sequenceName = "payment_seq", allocationSize = 50)
  private Long id;

  @Column(name = "pa_fiscal_code", nullable = false, length = 11)
  private String paFiscalCode;

  @Column(name = "notice_number", nullable = false, length = 18)
  private String noticeNumber;

  @Column(name = "projection_revision", nullable = false)
  private long projectionRevision;

  @Column(name = "timeline_incomplete", nullable = false)
  private boolean timelineIncomplete;

  @Column(name = "current_state", length = 32)
  private String currentState;

  @Column(name = "first_seen_at", nullable = false)
  private Instant firstSeenAt;

  @OneToMany(mappedBy = "payment", fetch = FetchType.LAZY)
  @OrderBy("id")
  private List<PaymentTransition> transitions = new ArrayList<>();
}

