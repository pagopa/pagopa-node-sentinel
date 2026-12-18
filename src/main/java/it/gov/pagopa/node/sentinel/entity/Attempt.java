package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Payment attempt, unique by its public id. */
@Entity
@Table(name = "attempt")
@Getter
@Setter
@NoArgsConstructor
public class Attempt {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "attempt_seq")
  @SequenceGenerator(name = "attempt_seq", sequenceName = "attempt_seq", allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false)
  private Payment payment;

  @Column(name = "attempt_id", nullable = false, length = 64)
  private String attemptId;

  @Column(name = "payment_token", length = 128)
  private String paymentToken;

  @Column(name = "service_identifier", length = 64)
  private String serviceIdentifier;

  @Column(name = "psp", length = 64)
  private String psp;

  @Column(name = "stazione", length = 64)
  private String stazione;

  @Column(name = "canale", length = 64)
  private String canale;

  @Column(name = "attempt_started_at")
  private Instant attemptStartedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "start_timestamp_basis", nullable = false, length = 16)
  private TimestampBasis startTimestampBasis;

  @Column(name = "first_seen_at", nullable = false)
  private Instant firstSeenAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "timeline_incomplete", nullable = false)
  private boolean timelineIncomplete;

  @Column(name = "current_state", nullable = false, length = 32)
  private String currentState;

  @OneToMany(mappedBy = "attempt", fetch = FetchType.LAZY)
  @OrderBy("id")
  private List<AttemptTransition> transitions = new ArrayList<>();
}

