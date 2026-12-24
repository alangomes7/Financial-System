package br.com.financial.inventory.entity;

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

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "stock_movements")
public class StockMovement {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "product_id", nullable = false, updatable = false)
  private UUID productId;

  @Column(name = "reservation_id", updatable = false)
  private UUID reservationId;

  @Enumerated(EnumType.STRING)
  @Column(name = "movement_type", nullable = false, updatable = false, length = 30)
  private StockMovementType movementType;

  @Column(name = "quantity_change", nullable = false, updatable = false)
  private Integer quantityChange;

  @Column(name = "previous_quantity", nullable = false, updatable = false)
  private Integer previousQuantity;

  @Column(name = "new_quantity", nullable = false, updatable = false)
  private Integer newQuantity;

  @Column(name = "reason", updatable = false, length = 255)
  private String reason;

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
