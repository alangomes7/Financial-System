package br.com.financial.sale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "payments")
public class PaymentModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PaymentDirection direction;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Column(name = "payment_date", nullable = false)
  private LocalDate paymentDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private PaymentMethod method;

  @Column(length = 255)
  private String reference;

  @Column(name = "is_refund", nullable = false)
  private boolean refund = false;

  @Column(name = "reverses_payment_id")
  private UUID reversesPaymentId;

  @Column(name = "cash_account_id")
  private UUID cashAccountId;

  @Column(name = "idempotency_key", length = 128)
  private String idempotencyKey;

  @Column(name = "reversal_reason", length = 500)
  private String reversalReason;

  @Column(name = "reversed_at")
  private Instant reversedAt;

  @Column(name = "reversed_by")
  private UUID reversedBy;

  @Version
  @Column(nullable = false)
  private long version;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PaymentStatus status = PaymentStatus.POSTED;

  @Column(name = "created_by", nullable = false)
  private UUID createdBy;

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

  public PaymentDirection getDirection() {
    return direction;
  }

  public void setDirection(PaymentDirection direction) {
    this.direction = direction;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public void setAmount(BigDecimal amount) {
    this.amount = amount;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public void setPaymentDate(LocalDate paymentDate) {
    this.paymentDate = paymentDate;
  }

  public PaymentMethod getMethod() {
    return method;
  }

  public void setMethod(PaymentMethod method) {
    this.method = method;
  }

  public String getReference() {
    return reference;
  }

  public void setReference(String reference) {
    this.reference = reference;
  }

  public boolean isRefund() {
    return refund;
  }

  public void setRefund(boolean refund) {
    this.refund = refund;
  }

  public UUID getReversesPaymentId() {
    return reversesPaymentId;
  }

  public void setReversesPaymentId(UUID reversesPaymentId) {
    this.reversesPaymentId = reversesPaymentId;
  }

  public PaymentStatus getStatus() {
    return status;
  }

  public void setStatus(PaymentStatus status) {
    this.status = status;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(UUID createdBy) {
    this.createdBy = createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public UUID getCashAccountId() {
    return cashAccountId;
  }

  public void setCashAccountId(UUID cashAccountId) {
    this.cashAccountId = cashAccountId;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public void setIdempotencyKey(String idempotencyKey) {
    this.idempotencyKey = idempotencyKey;
  }

  public String getReversalReason() {
    return reversalReason;
  }

  public void setReversalReason(String reversalReason) {
    this.reversalReason = reversalReason;
  }

  public Instant getReversedAt() {
    return reversedAt;
  }

  public void setReversedAt(Instant reversedAt) {
    this.reversedAt = reversedAt;
  }

  public UUID getReversedBy() {
    return reversedBy;
  }

  public void setReversedBy(UUID reversedBy) {
    this.reversedBy = reversedBy;
  }

  public long getVersion() {
    return version;
  }
}
