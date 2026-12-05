package br.com.financial.whatsapp.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "whatsapp_messages")
public class WhatsAppMessageEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "integration_id", nullable = false)
  private UUID integrationId;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(name = "sale_id")
  private UUID saleId;

  @Column(name = "recipient_phone", nullable = false, length = 30)
  private String recipientPhone;

  @Enumerated(EnumType.STRING)
  @Column(name = "message_type", nullable = false, length = 20)
  private WhatsAppMessageType messageType;

  @Enumerated(EnumType.STRING)
  @Column(name = "purpose", nullable = false, length = 30)
  private WhatsAppMessagePurpose purpose = WhatsAppMessagePurpose.GENERAL;

  @Column(columnDefinition = "text")
  private String body;

  @Column(length = 1024)
  private String caption;

  @Column(name = "template_name", length = 255)
  private String templateName;

  @Column(name = "template_language", length = 20)
  private String templateLanguage;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "template_parameters", columnDefinition = "jsonb")
  private List<String> templateParameters;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WhatsAppMessageStatus status = WhatsAppMessageStatus.QUEUED;

  @Column(name = "provider_message_id", length = 255)
  private String providerMessageId;

  @Column(name = "idempotency_key", nullable = false, length = 100)
  private String idempotencyKey;

  @Column(name = "error_message", length = 1000)
  private String errorMessage;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "next_attempt_at")
  private Instant nextAttemptAt;

  @Column(name = "last_attempt_at")
  private Instant lastAttemptAt;

  @Column(name = "provider_request_started_at")
  private Instant providerRequestStartedAt;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  @Column(name = "ambiguous_outcome", nullable = false)
  private boolean ambiguousOutcome;

  @Column(name = "created_by")
  private UUID createdBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "sent_at")
  private Instant sentAt;

  @Column(name = "delivered_at")
  private Instant deliveredAt;

  @Column(name = "read_at")
  private Instant readAt;

  @Column(name = "failed_at")
  private Instant failedAt;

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

  public UUID getIntegrationId() {
    return integrationId;
  }

  public void setIntegrationId(UUID integrationId) {
    this.integrationId = integrationId;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public void setCustomerId(UUID customerId) {
    this.customerId = customerId;
  }

  public UUID getSaleId() {
    return saleId;
  }

  public void setSaleId(UUID saleId) {
    this.saleId = saleId;
  }

  public String getRecipientPhone() {
    return recipientPhone;
  }

  public void setRecipientPhone(String recipientPhone) {
    this.recipientPhone = recipientPhone;
  }

  public WhatsAppMessageType getMessageType() {
    return messageType;
  }

  public void setMessageType(WhatsAppMessageType messageType) {
    this.messageType = messageType;
  }

  public WhatsAppMessagePurpose getPurpose() {
    return purpose;
  }

  public void setPurpose(WhatsAppMessagePurpose purpose) {
    this.purpose = purpose;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String body) {
    this.body = body;
  }

  public String getCaption() {
    return caption;
  }

  public void setCaption(String caption) {
    this.caption = caption;
  }

  public String getTemplateName() {
    return templateName;
  }

  public void setTemplateName(String templateName) {
    this.templateName = templateName;
  }

  public String getTemplateLanguage() {
    return templateLanguage;
  }

  public void setTemplateLanguage(String templateLanguage) {
    this.templateLanguage = templateLanguage;
  }

  public List<String> getTemplateParameters() {
    return templateParameters;
  }

  public void setTemplateParameters(List<String> templateParameters) {
    this.templateParameters = templateParameters;
  }

  public WhatsAppMessageStatus getStatus() {
    return status;
  }

  public void setStatus(WhatsAppMessageStatus status) {
    this.status = status;
  }

  public String getProviderMessageId() {
    return providerMessageId;
  }

  public void setProviderMessageId(String providerMessageId) {
    this.providerMessageId = providerMessageId;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public void setIdempotencyKey(String idempotencyKey) {
    this.idempotencyKey = idempotencyKey;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public void setErrorMessage(String errorMessage) {
    this.errorMessage = errorMessage;
  }

  public int getRetryCount() {
    return retryCount;
  }

  public void setRetryCount(int retryCount) {
    this.retryCount = retryCount;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public void setNextAttemptAt(Instant nextAttemptAt) {
    this.nextAttemptAt = nextAttemptAt;
  }

  public Instant getLastAttemptAt() {
    return lastAttemptAt;
  }

  public void setLastAttemptAt(Instant lastAttemptAt) {
    this.lastAttemptAt = lastAttemptAt;
  }

  public Instant getProviderRequestStartedAt() {
    return providerRequestStartedAt;
  }

  public void setProviderRequestStartedAt(Instant providerRequestStartedAt) {
    this.providerRequestStartedAt = providerRequestStartedAt;
  }

  public Instant getLockedUntil() {
    return lockedUntil;
  }

  public void setLockedUntil(Instant lockedUntil) {
    this.lockedUntil = lockedUntil;
  }

  public boolean isAmbiguousOutcome() {
    return ambiguousOutcome;
  }

  public void setAmbiguousOutcome(boolean ambiguousOutcome) {
    this.ambiguousOutcome = ambiguousOutcome;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(UUID createdBy) {
    this.createdBy = createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public void setSentAt(Instant sentAt) {
    this.sentAt = sentAt;
  }

  public Instant getDeliveredAt() {
    return deliveredAt;
  }

  public void setDeliveredAt(Instant deliveredAt) {
    this.deliveredAt = deliveredAt;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public void setReadAt(Instant readAt) {
    this.readAt = readAt;
  }

  public Instant getFailedAt() {
    return failedAt;
  }

  public void setFailedAt(Instant failedAt) {
    this.failedAt = failedAt;
  }
}
