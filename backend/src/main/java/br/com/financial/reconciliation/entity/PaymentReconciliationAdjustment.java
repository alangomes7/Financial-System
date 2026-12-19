package br.com.financial.reconciliation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "payment_reconciliation_adjustments")
public class PaymentReconciliationAdjustment {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, length = 20, updatable = false)
  private FinancialSourceType sourceType;

  @Column(name = "source_id", nullable = false, updatable = false)
  private UUID sourceId;

  @Column(name = "payment_id", updatable = false)
  private UUID paymentId;

  @Column(name = "installment_id", updatable = false)
  private UUID installmentId;

  @Enumerated(EnumType.STRING)
  @Column(name = "adjustment_type", nullable = false, length = 40, updatable = false)
  private ReconciliationAdjustmentType adjustmentType;

  @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(name = "description", columnDefinition = "TEXT", updatable = false)
  private String description;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = Instant.now();
    }
  }
}
