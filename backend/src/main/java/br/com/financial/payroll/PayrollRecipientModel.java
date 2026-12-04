package br.com.financial.payroll;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "payroll_recipients")
public class PayrollRecipientModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(nullable = false)
  private String name;

  private String document;
  private String contact;
  private String notes;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @Column(name = "created_by", nullable = false)
  private UUID createdBy;

  @Column(name = "updated_by")
  private UUID updatedBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private Instant updatedAt;

  protected PayrollRecipientModel() {}

  public PayrollRecipientModel(
      UUID companyId, String name, String document, String contact, String notes, UUID actor) {
    this.companyId = companyId;
    this.name = name;
    this.document = document;
    this.contact = contact;
    this.notes = notes;
    this.createdBy = actor;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getName() {
    return name;
  }

  public String getDocument() {
    return document;
  }

  public String getContact() {
    return contact;
  }

  public String getNotes() {
    return notes;
  }

  public boolean isActive() {
    return active;
  }
}
