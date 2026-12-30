package br.com.financial.reservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reservations")
public class Reservation {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "reservation_number", nullable = false, updatable = false)
  private Integer reservationNumber;

  @Column(name = "reservation_date", nullable = false)
  private Instant reservationDate;

  @Column(name = "expected_delivery_date")
  private LocalDate expectedDeliveryDate;

  @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal totalAmount;

  @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal discountAmount = BigDecimal.ZERO;

  @Column(name = "payment_day")
  private Integer paymentDay;

  @Column(name = "notes", columnDefinition = "TEXT")
  private String notes;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private ReservationStatus status = ReservationStatus.PENDING;

  @Enumerated(EnumType.STRING)
  @Column(name = "origin", nullable = false, length = 20)
  private ReservationOrigin origin = ReservationOrigin.RESERVATION;

  @Column(name = "confirmed_at")
  private Instant confirmedAt;

  @Column(name = "salle_at")
  private Instant salleAt;

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Column(name = "stock_allocated", nullable = false)
  private boolean stockAllocated = true;

  @Column(name = "legacy_sale_number", updatable = false)
  private Integer legacySaleNumber;

  @Column(name = "sale_name", length = 180)
  private String saleName;

  @Column(name = "custom_name", nullable = false)
  private boolean customName = false;

  @Enumerated(EnumType.STRING)
  @Column(name = "installment_configuration_mode", nullable = false, length = 20)
  private InstallmentConfigurationMode installmentConfigurationMode =
      InstallmentConfigurationMode.EQUAL;

  @Column(name = "client_request_id", length = 64, updatable = false)
  private String clientRequestId;

  @Version
  @Column(name = "version", nullable = false)
  private Long version = 0L;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.reservationDate == null) {
      this.reservationDate = now;
    }
    if (this.discountAmount == null) {
      this.discountAmount = BigDecimal.ZERO;
    }
    if (this.origin == null) {
      this.origin = ReservationOrigin.RESERVATION;
    }
    if (this.installmentConfigurationMode == null) {
      this.installmentConfigurationMode = InstallmentConfigurationMode.EQUAL;
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public boolean isSalleRecord() {
    return (this.status != null && this.status.isSalleStage())
        || this.origin == ReservationOrigin.SALLE;
  }
}
