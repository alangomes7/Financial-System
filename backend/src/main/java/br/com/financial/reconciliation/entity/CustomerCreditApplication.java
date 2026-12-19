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
@Table(name = "customer_credit_applications")
public class CustomerCreditApplication {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "credit_id", nullable = false, updatable = false)
  private UUID creditId;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 20, updatable = false)
  private FinancialSourceType targetType;

  @Column(name = "target_id", nullable = false, updatable = false)
  private UUID targetId;

  @Column(name = "target_installment_id", updatable = false)
  private UUID targetInstallmentId;

  @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(name = "applied_at", nullable = false, updatable = false)
  private Instant appliedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.appliedAt == null) {
      this.appliedAt = now;
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
  }
}
