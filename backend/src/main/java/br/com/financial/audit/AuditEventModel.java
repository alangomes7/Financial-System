package br.com.financial.audit;

import br.com.financial.auth.AccountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_events")
public class AuditEventModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "actor_id")
  private UUID actorId;

  @Enumerated(EnumType.STRING)
  @Column(name = "actor_type", length = 32)
  private AccountType actorType;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 64)
  private AuditAction action;

  @Column(name = "resource_type", nullable = false, length = 64)
  private String resourceType;

  @Column(name = "resource_id")
  private UUID resourceId;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  protected AuditEventModel() {}

  public AuditEventModel(
      UUID companyId,
      UUID actorId,
      AccountType actorType,
      AuditAction action,
      String resourceType,
      UUID resourceId,
      Instant occurredAt) {
    this.companyId = companyId;
    this.actorId = actorId;
    this.actorType = actorType;
    this.action = action;
    this.resourceType = resourceType;
    this.resourceId = resourceId;
    this.occurredAt = occurredAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getActorId() {
    return actorId;
  }

  public AccountType getActorType() {
    return actorType;
  }

  public AuditAction getAction() {
    return action;
  }

  public String getResourceType() {
    return resourceType;
  }

  public UUID getResourceId() {
    return resourceId;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }
}
