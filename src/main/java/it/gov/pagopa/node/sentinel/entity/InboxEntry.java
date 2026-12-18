package it.gov.pagopa.node.sentinel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Processed Event Hubs event, kept only to discard redeliveries. */
@Entity
@Table(name = "ingestion_inbox")
@Getter
@Setter
@NoArgsConstructor
public class InboxEntry {

  @EmbeddedId private Key key;

  @Column(name = "event_hub", length = 512)
  private String eventHub;

  @Column(name = "partition_id", length = 32)
  private String partitionId;

  @Column(name = "sequence_number")
  private Long sequenceNumber;

  @Column(name = "outcome", nullable = false, length = 16)
  private String outcome;

  @Column(name = "processed_at", nullable = false)
  private Instant processedAt;

  /**
   * Inbox key: a redelivered event keeps its enqueued time, so it hits the same daily partition.
   *
   * @param enqueuedAt Event Hubs enqueued time (partition key)
   * @param dedupKey deduplication key of the event
   */
  @Embeddable
  public record Key(
      @Column(name = "enqueued_at", nullable = false) Instant enqueuedAt,
      @Column(name = "dedup_key", nullable = false, length = 128) String dedupKey)
      implements Serializable {}
}

