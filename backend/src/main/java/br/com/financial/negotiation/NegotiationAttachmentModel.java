package br.com.financial.negotiation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "negotiation_attachments")
public class NegotiationAttachmentModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "negotiation_id", nullable = false)
  private NegotiationModel negotiation;

  @Column(name = "file_name", nullable = false)
  private String fileName;

  @Column(name = "content_type", nullable = false)
  private String contentType;

  @Column(name = "storage_key", nullable = false, unique = true)
  private String storageKey;

  @Column(name = "uploaded_by", nullable = false)
  private UUID uploadedBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public NegotiationModel getNegotiation() {
    return negotiation;
  }

  public void setNegotiation(NegotiationModel v) {
    negotiation = v;
  }

  public String getFileName() {
    return fileName;
  }

  public void setFileName(String v) {
    fileName = v;
  }

  public String getContentType() {
    return contentType;
  }

  public void setContentType(String v) {
    contentType = v;
  }

  public String getStorageKey() {
    return storageKey;
  }

  public void setStorageKey(String v) {
    storageKey = v;
  }

  public UUID getUploadedBy() {
    return uploadedBy;
  }

  public void setUploadedBy(UUID v) {
    uploadedBy = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
