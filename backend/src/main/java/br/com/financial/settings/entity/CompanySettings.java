package br.com.financial.settings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "company_settings")
public class CompanySettings {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "timezone", nullable = false, length = 64)
  private String timezone = "America/Sao_Paulo";

  @Column(name = "logo_storage_key", length = 500)
  private String logoStorageKey;

  @Column(name = "logo_content_type", length = 100)
  private String logoContentType;

  @Column(name = "logo_width_pt")
  private Float logoWidthPt;

  @Column(name = "logo_height_pt")
  private Float logoHeightPt;

  @Column(name = "brand_primary_color", length = 7)
  private String brandPrimaryColor;

  @Column(name = "brand_secondary_color", length = 7)
  private String brandSecondaryColor;

  @Column(name = "brand_accent_color", length = 7)
  private String brandAccentColor;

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
