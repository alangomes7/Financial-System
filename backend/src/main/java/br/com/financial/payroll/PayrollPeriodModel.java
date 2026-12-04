package br.com.financial.payroll;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "payroll_periods")
public class PayrollPeriodModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "recipient_id")
  private PayrollRecipientModel recipient;

  @Column(name = "period_start", nullable = false)
  private LocalDate periodStart;

  @Column(name = "period_end", nullable = false)
  private LocalDate periodEnd;

  @Column(name = "payment_date")
  private LocalDate paymentDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PayrollPeriodStatus status;

  @Column(name = "gross_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal grossAmount;

  @Column(name = "additions_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal additionsAmount;

  @Column(name = "deductions_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal deductionsAmount;

  @Column(name = "net_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal netAmount;

  private String description;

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

  protected PayrollPeriodModel() {}

  public PayrollPeriodModel(
      UUID companyId,
      PayrollRecipientModel recipient,
      LocalDate start,
      LocalDate end,
      LocalDate paymentDate,
      BigDecimal gross,
      BigDecimal additions,
      BigDecimal deductions,
      String description,
      UUID actor) {
    this.companyId = companyId;
    this.recipient = recipient;
    this.periodStart = start;
    this.periodEnd = end;
    this.paymentDate = paymentDate;
    this.status = PayrollPeriodStatus.DRAFT;
    this.grossAmount = gross;
    this.additionsAmount = additions;
    this.deductionsAmount = deductions;
    this.netAmount = gross.add(additions).subtract(deductions);
    this.description = description;
    this.createdBy = actor;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public PayrollRecipientModel getRecipient() {
    return recipient;
  }

  public LocalDate getPeriodStart() {
    return periodStart;
  }

  public LocalDate getPeriodEnd() {
    return periodEnd;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public PayrollPeriodStatus getStatus() {
    return status;
  }

  public BigDecimal getGrossAmount() {
    return grossAmount;
  }

  public BigDecimal getAdditionsAmount() {
    return additionsAmount;
  }

  public BigDecimal getDeductionsAmount() {
    return deductionsAmount;
  }

  public BigDecimal getNetAmount() {
    return netAmount;
  }

  public String getDescription() {
    return description;
  }

  public void issue() {
    status = PayrollPeriodStatus.ISSUED;
  }

  public void correct(
      LocalDate start,
      LocalDate end,
      LocalDate payment,
      BigDecimal gross,
      BigDecimal additions,
      BigDecimal deductions,
      String details,
      UUID actor) {
    this.periodStart = start;
    this.periodEnd = end;
    this.paymentDate = payment;
    this.grossAmount = gross;
    this.additionsAmount = additions;
    this.deductionsAmount = deductions;
    this.netAmount = gross.add(additions).subtract(deductions);
    this.description = details;
    this.status = PayrollPeriodStatus.CORRECTED;
    this.updatedBy = actor;
  }
}
