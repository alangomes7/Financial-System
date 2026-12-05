package br.com.financial.whatsapp.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "whatsapp_templates")
public class WhatsAppTemplateEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "provider_template_id", length = 128)
  private String providerTemplateId;

  @Column(name = "template_name", nullable = false, length = 255)
  private String templateName;

  @Column(name = "language_code", nullable = false, length = 20)
  private String languageCode;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WhatsAppTemplateStatus status = WhatsAppTemplateStatus.PENDING;

  @Column(nullable = false, length = 30)
  private String category;

  @Column(name = "body_preview", columnDefinition = "text")
  private String bodyPreview;

  @Column(name = "parameter_count", nullable = false)
  private int parameterCount;

  @Column(name = "last_synced_at")
  private Instant lastSyncedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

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

  public String getProviderTemplateId() {
    return providerTemplateId;
  }

  public void setProviderTemplateId(String providerTemplateId) {
    this.providerTemplateId = providerTemplateId;
  }

  public String getTemplateName() {
    return templateName;
  }

  public void setTemplateName(String templateName) {
    this.templateName = templateName;
  }

  public String getLanguageCode() {
    return languageCode;
  }

  public void setLanguageCode(String languageCode) {
    this.languageCode = languageCode;
  }

  public WhatsAppTemplateStatus getStatus() {
    return status;
  }

  public void setStatus(WhatsAppTemplateStatus status) {
    this.status = status;
  }

  public String getCategory() {
    return category;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public String getBodyPreview() {
    return bodyPreview;
  }

  public void setBodyPreview(String bodyPreview) {
    this.bodyPreview = bodyPreview;
  }

  public int getParameterCount() {
    return parameterCount;
  }

  public void setParameterCount(int parameterCount) {
    this.parameterCount = parameterCount;
  }

  public Instant getLastSyncedAt() {
    return lastSyncedAt;
  }

  public void setLastSyncedAt(Instant lastSyncedAt) {
    this.lastSyncedAt = lastSyncedAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
