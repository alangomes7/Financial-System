package br.com.financial.expense;

import br.com.financial.supplier.SupplierModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "accounts_payable")
public class AccountPayableModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "expense_id", nullable = false)
  private ExpenseModel expense;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "supplier_id", nullable = true)
  private SupplierModel supplier;

  @Column(name = "supplier_name", length = 200)
  private String supplierName;

  @Column(name = "installment_number", nullable = false)
  private int installmentNumber;

  @Column(name = "installment_count", nullable = false)
  private int installmentCount;

  @Column(name = "original_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal originalAmount;

  @Column(name = "allocated_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal allocatedAmount;

  @Column(name = "outstanding_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal outstandingAmount;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PayableStatus status;

  @Column(name = "cancellation_reason", length = 500)
  private String cancellationReason;

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Column(name = "cancelled_by")
  private UUID cancelledBy;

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

  @Version
  @Column(nullable = false)
  private long version;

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

  public ExpenseModel getExpense() {
    return expense;
  }

  public void setExpense(ExpenseModel expense) {
    this.expense = expense;
  }

  public SupplierModel getSupplier() {
    return supplier;
  }

  public void setSupplier(SupplierModel supplier) {
    this.supplier = supplier;
  }

  public String getSupplierName() {
    return supplierName;
  }

  public void setSupplierName(String supplierName) {
    this.supplierName = supplierName;
  }

  public int getInstallmentNumber() {
    return installmentNumber;
  }

  public void setInstallmentNumber(int installmentNumber) {
    this.installmentNumber = installmentNumber;
  }

  public int getInstallmentCount() {
    return installmentCount;
  }

  public void setInstallmentCount(int installmentCount) {
    this.installmentCount = installmentCount;
  }

  public BigDecimal getOriginalAmount() {
    return originalAmount;
  }

  public void setOriginalAmount(BigDecimal originalAmount) {
    this.originalAmount = originalAmount;
  }

  public BigDecimal getAllocatedAmount() {
    return allocatedAmount;
  }

  public void setAllocatedAmount(BigDecimal allocatedAmount) {
    this.allocatedAmount = allocatedAmount;
  }

  public BigDecimal getOutstandingAmount() {
    return outstandingAmount;
  }

  public void setOutstandingAmount(BigDecimal outstandingAmount) {
    this.outstandingAmount = outstandingAmount;
  }

  public LocalDate getDueDate() {
    return dueDate;
  }

  public void setDueDate(LocalDate dueDate) {
    this.dueDate = dueDate;
  }

  public PayableStatus getStatus() {
    return status;
  }

  public void setStatus(PayableStatus status) {
    this.status = status;
  }

  public String getCancellationReason() {
    return cancellationReason;
  }

  public void setCancellationReason(String cancellationReason) {
    this.cancellationReason = cancellationReason;
  }

  public Instant getCancelledAt() {
    return cancelledAt;
  }

  public void setCancelledAt(Instant cancelledAt) {
    this.cancelledAt = cancelledAt;
  }

  public UUID getCancelledBy() {
    return cancelledBy;
  }

  public void setCancelledBy(UUID cancelledBy) {
    this.cancelledBy = cancelledBy;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(UUID createdBy) {
    this.createdBy = createdBy;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(UUID updatedBy) {
    this.updatedBy = updatedBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
