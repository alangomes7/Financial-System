package br.com.financial.whatsapp.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "whatsapp_message_statuses")
public class WhatsAppMessageStatusEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "message_id", nullable = false, updatable = false)
  private UUID messageId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WhatsAppMessageStatus status;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Column(name = "provider_timestamp")
  private Instant providerTimestamp;

  @Column(name = "webhook_event_id")
  private UUID webhookEventId;

  @Column(length = 1000)
  private String detail;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public UUID getMessageId() {
    return messageId;
  }

  public void setMessageId(UUID messageId) {
    this.messageId = messageId;
  }

  public WhatsAppMessageStatus getStatus() {
    return status;
  }

  public void setStatus(WhatsAppMessageStatus status) {
    this.status = status;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public void setOccurredAt(Instant occurredAt) {
    this.occurredAt = occurredAt;
  }

  public Instant getProviderTimestamp() {
    return providerTimestamp;
  }

  public void setProviderTimestamp(Instant providerTimestamp) {
    this.providerTimestamp = providerTimestamp;
  }

  public UUID getWebhookEventId() {
    return webhookEventId;
  }

  public void setWebhookEventId(UUID webhookEventId) {
    this.webhookEventId = webhookEventId;
  }

  public String getDetail() {
    return detail;
  }

  public void setDetail(String detail) {
    this.detail = detail;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
