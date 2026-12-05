package br.com.financial.whatsapp.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "whatsapp_integrations")
public class WhatsAppIntegrationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, unique = true, updatable = false)
  private UUID companyId;

  @Column(name = "business_account_id", nullable = false, length = 128)
  private String businessAccountId;

  @Column(name = "phone_number_id", nullable = false, length = 128)
  private String phoneNumberId;

  @Column(name = "display_phone_number", length = 40)
  private String displayPhoneNumber;

  @Column(name = "verified_name", length = 255)
  private String verifiedName;

  @Column(name = "access_token_ciphertext", nullable = false, columnDefinition = "text")
  private String accessTokenCiphertext;

  @Column(name = "token_expires_at")
  private Instant tokenExpiresAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WhatsAppIntegrationStatus status = WhatsAppIntegrationStatus.CONNECTED;

  @Column(name = "last_error", length = 1000)
  private String lastError;

  @Column(name = "business_account_name", length = 255)
  private String businessAccountName;

  @Column(name = "business_account_status", length = 60)
  private String businessAccountStatus;

  @Column(name = "webhook_subscribed", nullable = false)
  private boolean webhookSubscribed;

  @Column(name = "last_verified_at")
  private Instant lastVerifiedAt;

  @CreationTimestamp
  @Column(name = "connected_at", nullable = false)
  private Instant connectedAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "disconnected_at")
  private Instant disconnectedAt;

  @Column(name = "connected_by")
  private UUID connectedBy;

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

  public String getBusinessAccountId() {
    return businessAccountId;
  }

  public void setBusinessAccountId(String businessAccountId) {
    this.businessAccountId = businessAccountId;
  }

  public String getPhoneNumberId() {
    return phoneNumberId;
  }

  public void setPhoneNumberId(String phoneNumberId) {
    this.phoneNumberId = phoneNumberId;
  }

  public String getDisplayPhoneNumber() {
    return displayPhoneNumber;
  }

  public void setDisplayPhoneNumber(String displayPhoneNumber) {
    this.displayPhoneNumber = displayPhoneNumber;
  }

  public String getVerifiedName() {
    return verifiedName;
  }

  public void setVerifiedName(String verifiedName) {
    this.verifiedName = verifiedName;
  }

  public String getAccessTokenCiphertext() {
    return accessTokenCiphertext;
  }

  public void setAccessTokenCiphertext(String accessTokenCiphertext) {
    this.accessTokenCiphertext = accessTokenCiphertext;
  }

  public Instant getTokenExpiresAt() {
    return tokenExpiresAt;
  }

  public void setTokenExpiresAt(Instant tokenExpiresAt) {
    this.tokenExpiresAt = tokenExpiresAt;
  }

  public WhatsAppIntegrationStatus getStatus() {
    return status;
  }

  public void setStatus(WhatsAppIntegrationStatus status) {
    this.status = status;
  }

  public String getLastError() {
    return lastError;
  }

  public void setLastError(String lastError) {
    this.lastError = lastError;
  }

  public String getBusinessAccountName() {
    return businessAccountName;
  }

  public void setBusinessAccountName(String businessAccountName) {
    this.businessAccountName = businessAccountName;
  }

  public String getBusinessAccountStatus() {
    return businessAccountStatus;
  }

  public void setBusinessAccountStatus(String businessAccountStatus) {
    this.businessAccountStatus = businessAccountStatus;
  }

  public boolean isWebhookSubscribed() {
    return webhookSubscribed;
  }

  public void setWebhookSubscribed(boolean webhookSubscribed) {
    this.webhookSubscribed = webhookSubscribed;
  }

  public Instant getLastVerifiedAt() {
    return lastVerifiedAt;
  }

  public void setLastVerifiedAt(Instant lastVerifiedAt) {
    this.lastVerifiedAt = lastVerifiedAt;
  }

  public Instant getConnectedAt() {
    return connectedAt;
  }

  public void setConnectedAt(Instant connectedAt) {
    this.connectedAt = connectedAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public Instant getDisconnectedAt() {
    return disconnectedAt;
  }

  public void setDisconnectedAt(Instant disconnectedAt) {
    this.disconnectedAt = disconnectedAt;
  }

  public UUID getConnectedBy() {
    return connectedBy;
  }

  public void setConnectedBy(UUID connectedBy) {
    this.connectedBy = connectedBy;
  }
}
