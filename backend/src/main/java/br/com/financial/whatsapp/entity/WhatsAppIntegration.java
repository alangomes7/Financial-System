package br.com.financial.whatsapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
@Table(name = "whatsapp_integrations")
public class WhatsAppIntegration {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "waba_id", nullable = false, length = 100)
  private String wabaId;

  @Column(name = "phone_number_id", nullable = false, length = 100)
  private String phoneNumberId;

  @Column(name = "display_phone_number", length = 30)
  private String displayPhoneNumber;

  @Column(name = "encrypted_access_token", nullable = false, columnDefinition = "TEXT")
  private String encryptedAccessToken;

  @Column(name = "token_expires_at")
  private Instant tokenExpiresAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private WhatsAppIntegrationStatus status = WhatsAppIntegrationStatus.CONNECTED;

  @Column(name = "verified_at")
  private Instant verifiedAt;

  @Column(name = "last_error", columnDefinition = "TEXT")
  private String lastError;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }
}
