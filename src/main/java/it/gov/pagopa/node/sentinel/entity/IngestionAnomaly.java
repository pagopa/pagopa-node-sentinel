package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Anomaly found while ingesting an event. */
@Entity
@Table(name = "ingestion_anomaly")
@Getter
@Setter
@NoArgsConstructor
public class IngestionAnomaly {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ingestion_anomaly_seq")
  @SequenceGenerator(
      name = "ingestion_anomaly_seq",
      sequenceName = "ingestion_anomaly_seq",
      allocationSize = 50)
  private Long id;

  @Column(name = "type", nullable = false, length = 32)
  private String type;

  @Column(name = "unique_id", length = 128)
  private String uniqueId;

  @Column(name = "pa_fiscal_code", length = 11)
  private String paFiscalCode;

  @Column(name = "notice_number", length = 18)
  private String noticeNumber;

  @Column(name = "payment_token", length = 128)
  private String paymentToken;

  @Column(name = "detail", length = 512)
  private String detail;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;
}

