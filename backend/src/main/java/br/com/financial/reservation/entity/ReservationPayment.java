package br.com.financial.reservation.entity;

import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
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
@Table(name = "reservation_payments")
public class ReservationPayment {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "reservation_id", nullable = false, updatable = false)
  private UUID reservationId;

  @Column(name = "reservation_installment_id")
  private UUID reservationInstallmentId;

  @Column(name = "amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "payment_method", nullable = false, length = 30)
  private PaymentMethod paymentMethod;

  @Column(name = "payment_date", nullable = false)
  private Instant paymentDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PaymentStatus status = PaymentStatus.CONFIRMED;

  @Column(name = "transaction_reference", length = 150)
  private String transactionReference;

  @Column(name = "notes", columnDefinition = "TEXT")
  private String notes;

  @Enumerated(EnumType.STRING)
  @Column(name = "allocation_strategy", length = 20)
  private br.com.financial.payment.entity.PaymentAllocationStrategy allocationStrategy;

  @Enumerated(EnumType.STRING)
  @Column(name = "remaining_balance_strategy", length = 30)
  private br.com.financial.payment.entity.RemainingBalanceStrategy remainingBalanceStrategy;

  @Column(name = "down_payment", nullable = false)
  private boolean downPayment = false;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.paymentDate == null) {
      this.paymentDate = now;
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
  }
}
