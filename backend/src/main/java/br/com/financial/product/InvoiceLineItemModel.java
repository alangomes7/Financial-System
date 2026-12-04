package br.com.financial.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "invoice_line_items")
public class InvoiceLineItemModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "product_id", nullable = false)
  private ProductModel product;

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

  @Column(precision = 19, scale = 4)
  private BigDecimal quantity;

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

  @Column(name = "actor_id", nullable = false)
  private UUID actorId;

  @Column(name = "imported_at", nullable = false, updatable = false)
  private Instant importedAt;

  public InvoiceLineItemModel() {
    this.importedAt = Instant.now();
  }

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

  public ProductModel getProduct() {
    return product;
  }

  public void setProduct(ProductModel product) {
    this.product = product;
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

  public BigDecimal getQuantity() {
    return quantity;
  }

  public void setQuantity(BigDecimal quantity) {
    this.quantity = quantity;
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

  public UUID getActorId() {
    return actorId;
  }

  public void setActorId(UUID actorId) {
    this.actorId = actorId;
  }

  public Instant getImportedAt() {
    return importedAt;
  }

  public void setImportedAt(Instant importedAt) {
    this.importedAt = importedAt;
  }
}
