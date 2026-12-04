package br.com.financial.negotiation;

import br.com.financial.customer.CustomerModel;
import br.com.financial.sale.AccountReceivableModel;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "negotiations")
public class NegotiationModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false)
  private CustomerModel customer;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "receivable_id")
  private AccountReceivableModel receivable;

  @Column(name = "responsible_name", nullable = false, length = 255)
  private String responsibleName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private NegotiationStatus status;

  @Column(length = 1000)
  private String outcome;

  @Column(name = "next_follow_up_date")
  private LocalDate nextFollowUpDate;

  @Column(name = "created_by", nullable = false)
  private UUID createdBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public CustomerModel getCustomer() {
    return customer;
  }

  public void setCustomer(CustomerModel v) {
    customer = v;
  }

  public AccountReceivableModel getReceivable() {
    return receivable;
  }

  public void setReceivable(AccountReceivableModel v) {
    receivable = v;
  }

  public String getResponsibleName() {
    return responsibleName;
  }

  public void setResponsibleName(String v) {
    responsibleName = v;
  }

  public NegotiationStatus getStatus() {
    return status;
  }

  public void setStatus(NegotiationStatus v) {
    status = v;
  }

  public String getOutcome() {
    return outcome;
  }

  public void setOutcome(String v) {
    outcome = v;
  }

  public LocalDate getNextFollowUpDate() {
    return nextFollowUpDate;
  }

  public void setNextFollowUpDate(LocalDate v) {
    nextFollowUpDate = v;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(UUID v) {
    createdBy = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
