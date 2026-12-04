package br.com.financial.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "products")
public class ProductModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ProductKind kind;

  @Column(length = 100)
  private String code;

  @Column(nullable = false, length = 2000)
  private String description;

  @Column(length = 20)
  private String ncm;

  @Column(name = "cst_csosn", length = 10)
  private String cstCsosn;

  @Column(length = 10)
  private String cfop;

  @Column(length = 20)
  private String unit;

  @Column(name = "quantity_on_hand", precision = 19, scale = 4)
  private BigDecimal quantityOnHand;

  @Column(name = "unit_price", precision = 19, scale = 4)
  private BigDecimal unitPrice;

  @Column(name = "total_price", precision = 19, scale = 4)
  private BigDecimal totalPrice;

  @Column(precision = 19, scale = 4)
  private BigDecimal discount;

  @Column(name = "icms_base", precision = 19, scale = 4)
  private BigDecimal icmsBase;

  @Column(name = "icms_value", precision = 19, scale = 4)
  private BigDecimal icmsValue;

  @Column(name = "ipi_value", precision = 19, scale = 4)
  private BigDecimal ipiValue;

  @Column(name = "issqn_base", precision = 19, scale = 4)
  private BigDecimal issqnBase;

  @Column(name = "issqn_value", precision = 19, scale = 4)
  private BigDecimal issqnValue;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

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

  public ProductKind getKind() {
    return kind;
  }

  public void setKind(ProductKind kind) {
    this.kind = kind;
  }

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getNcm() {
    return ncm;
  }

  public void setNcm(String ncm) {
    this.ncm = ncm;
  }

  public String getCstCsosn() {
    return cstCsosn;
  }

  public void setCstCsosn(String cstCsosn) {
    this.cstCsosn = cstCsosn;
  }

  public String getCfop() {
    return cfop;
  }

  public void setCfop(String cfop) {
    this.cfop = cfop;
  }

  public String getUnit() {
    return unit;
  }

  public void setUnit(String unit) {
    this.unit = unit;
  }

  public BigDecimal getQuantityOnHand() {
    return quantityOnHand;
  }

  public void setQuantityOnHand(BigDecimal quantityOnHand) {
    this.quantityOnHand = quantityOnHand;
  }

  public BigDecimal getUnitPrice() {
    return unitPrice;
  }

  public void setUnitPrice(BigDecimal unitPrice) {
    this.unitPrice = unitPrice;
  }

  public BigDecimal getTotalPrice() {
    return totalPrice;
  }

  public void setTotalPrice(BigDecimal totalPrice) {
    this.totalPrice = totalPrice;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public void setDiscount(BigDecimal discount) {
    this.discount = discount;
  }

  public BigDecimal getIcmsBase() {
    return icmsBase;
  }

  public void setIcmsBase(BigDecimal icmsBase) {
    this.icmsBase = icmsBase;
  }

  public BigDecimal getIcmsValue() {
    return icmsValue;
  }

  public void setIcmsValue(BigDecimal icmsValue) {
    this.icmsValue = icmsValue;
  }

  public BigDecimal getIpiValue() {
    return ipiValue;
  }

  public void setIpiValue(BigDecimal ipiValue) {
    this.ipiValue = ipiValue;
  }

  public BigDecimal getIssqnBase() {
    return issqnBase;
  }

  public void setIssqnBase(BigDecimal issqnBase) {
    this.issqnBase = issqnBase;
  }

  public BigDecimal getIssqnValue() {
    return issqnValue;
  }

  public void setIssqnValue(BigDecimal issqnValue) {
    this.issqnValue = issqnValue;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }
}
