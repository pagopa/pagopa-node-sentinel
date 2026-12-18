package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

/** Receipt recipient of a payment, unique by its public id. */
@Entity
@Table(name = "recipient")
@Getter
@Setter
@NoArgsConstructor
public class Recipient {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "recipient_seq")
  @SequenceGenerator(name = "recipient_seq", sequenceName = "recipient_seq", allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false)
  private Payment payment;

  @Column(name = "recipient_id", nullable = false, length = 32)
  private String recipientId;

  @Column(name = "stazione_recipient", length = 64)
  private String stazioneRecipient;

  @Column(name = "first_seen_at", nullable = false)
  private Instant firstSeenAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "timeline_incomplete", nullable = false)
  private boolean timelineIncomplete;

  @Column(name = "current_state", length = 32)
  private String currentState;

  @OneToMany(mappedBy = "recipient", fetch = FetchType.LAZY)
  @OrderBy("id")
  private List<RecipientTransition> transitions = new ArrayList<>();
}

