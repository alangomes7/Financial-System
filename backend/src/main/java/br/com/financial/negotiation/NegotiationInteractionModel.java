package br.com.financial.negotiation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "negotiation_interactions")
public class NegotiationInteractionModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "negotiation_id", nullable = false)
  private NegotiationModel negotiation;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Column(nullable = false, length = 4000)
  private String note;

  @Column(length = 1000)
  private String outcome;

  @Column(name = "responsible_name", nullable = false, length = 255)
  private String responsibleName;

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

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public void setOccurredAt(Instant v) {
    occurredAt = v;
  }

  public String getNote() {
    return note;
  }

  public void setNote(String v) {
    note = v;
  }

  public String getOutcome() {
    return outcome;
  }

  public void setOutcome(String v) {
    outcome = v;
  }

  public String getResponsibleName() {
    return responsibleName;
  }

  public void setResponsibleName(String v) {
    responsibleName = v;
  }
}
