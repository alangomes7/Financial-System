package br.com.financial.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovementModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "product_id", nullable = false)
  private ProductModel product;

  @Column(name = "quantity_delta", nullable = false, precision = 19, scale = 4)
  private BigDecimal quantityDelta;

  @Column(nullable = false, length = 500)
  private String reason;

  @Column(name = "actor_id", nullable = false)
  private UUID actorId;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  protected InventoryMovementModel() {}

  public InventoryMovementModel(
      ProductModel product, BigDecimal quantityDelta, String reason, UUID actorId) {
    this.companyId = product.getCompanyId();
    this.product = product;
    this.quantityDelta = quantityDelta;
    this.reason = reason;
    this.actorId = actorId;
    this.occurredAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public ProductModel getProduct() {
    return product;
  }

  public BigDecimal getQuantityDelta() {
    return quantityDelta;
  }

  public String getReason() {
    return reason;
  }

  public UUID getActorId() {
    return actorId;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }
}
