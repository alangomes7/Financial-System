package br.com.financial.pdf.design;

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
@Table(name = "company_pdf_settings")
public class CompanyPdfSettings {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false, unique = true)
  private UUID companyId;

  @Column(name = "page_size", nullable = false, length = 20)
  private String pageSize = "A4";

  @Column(name = "page_orientation", nullable = false, length = 20)
  private String pageOrientation = "PORTRAIT";

  @Column(name = "header_enabled", nullable = false)
  private boolean headerEnabled = true;

  @Column(name = "header_design_json", columnDefinition = "TEXT")
  private String headerDesignJson;

  @Column(name = "footer_enabled", nullable = false)
  private boolean footerEnabled = true;

  @Column(name = "footer_design_json", columnDefinition = "TEXT")
  private String footerDesignJson;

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
    if (this.pageSize == null) {
      this.pageSize = "A4";
    }
    if (this.pageOrientation == null) {
      this.pageOrientation = "PORTRAIT";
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
