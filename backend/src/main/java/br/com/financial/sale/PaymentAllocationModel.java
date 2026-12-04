package br.com.financial.sale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "payment_allocations")
public class PaymentAllocationModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false)
  private PaymentModel payment;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "receivable_id")
  private AccountReceivableModel receivable;

  @Column(name = "payable_id")
  private UUID payableId;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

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

  public PaymentModel getPayment() {
    return payment;
  }

  public void setPayment(PaymentModel payment) {
    this.payment = payment;
  }

  public AccountReceivableModel getReceivable() {
    return receivable;
  }

  public void setReceivable(AccountReceivableModel receivable) {
    this.receivable = receivable;
  }

  public UUID getPayableId() {
    return payableId;
  }

  public void setPayableId(UUID payableId) {
    this.payableId = payableId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public void setAmount(BigDecimal amount) {
    this.amount = amount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
