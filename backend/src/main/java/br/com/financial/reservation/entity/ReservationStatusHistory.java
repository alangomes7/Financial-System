package br.com.financial.reservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Audit trail entry for a reservation lifecycle transition. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reservation_status_history")
public class ReservationStatusHistory {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "reservation_id", nullable = false, updatable = false)
  private UUID reservationId;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_status", length = 20, updatable = false)
  private ReservationStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "to_status", nullable = false, length = 20, updatable = false)
  private ReservationStatus toStatus;

  @Column(name = "changed_by", length = 255, updatable = false)
  private String changedBy;

  @Column(name = "reason", columnDefinition = "TEXT", updatable = false)
  private String reason;

  @Column(name = "changed_at", nullable = false, updatable = false)
  private Instant changedAt;

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.changedAt == null) {
      this.changedAt = Instant.now();
    }
  }
}
