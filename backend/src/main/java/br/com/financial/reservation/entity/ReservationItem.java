package br.com.financial.reservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reservation_items")
public class ReservationItem {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "reservation_id", nullable = false, updatable = false)
  private UUID reservationId;

  @Column(name = "product_id", nullable = false, updatable = false)
  private UUID productId;

  @Column(name = "product_name", nullable = false, updatable = false, length = 150)
  private String productName;

  @Column(name = "quantity", nullable = false, updatable = false)
  private Integer quantity;

  @Column(name = "unit_price", nullable = false, updatable = false, precision = 12, scale = 2)
  private BigDecimal unitPrice;

  @Column(name = "final_unit_price", nullable = false, precision = 12, scale = 2)
  private BigDecimal finalUnitPrice;

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.finalUnitPrice == null && this.unitPrice != null) {
      this.finalUnitPrice = this.unitPrice;
    }
  }
}
