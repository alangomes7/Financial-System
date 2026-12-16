package br.com.financial.whatsapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "webhook_events")
public class WebhookEvent {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "event_key", nullable = false, updatable = false, length = 200)
  private String eventKey;

  @Column(name = "provider_name", nullable = false, updatable = false, length = 50)
  private String providerName = "WHATSAPP_CLOUD";

  @Column(name = "event_type", nullable = false, updatable = false, length = 50)
  private String eventType;

  @Column(name = "external_message_id", updatable = false, length = 150)
  private String externalMessageId;

  @Column(name = "payload", nullable = false, updatable = false, columnDefinition = "TEXT")
  private String payload;

  @Enumerated(EnumType.STRING)
  @Column(name = "processing_status", nullable = false, length = 20)
  private WebhookProcessingStatus processingStatus = WebhookProcessingStatus.RECEIVED;

  @Column(name = "error_message", columnDefinition = "TEXT")
  private String errorMessage;

  @Column(name = "received_at", nullable = false, updatable = false)
  private Instant receivedAt;

  @Column(name = "processed_at")
  private Instant processedAt;

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.receivedAt == null) {
      this.receivedAt = Instant.now();
    }
  }
}
