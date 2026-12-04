package br.com.financial.supplier;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "suppliers")
public class SupplierModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "legal_name", nullable = false, length = 255)
  private String legalName;

  @Column(name = "trade_name", length = 255)
  private String tradeName;

  @Column(name = "tax_document", length = 14)
  private String taxDocument;

  @Column(name = "contact_name", length = 150)
  private String contactName;

  @Column(length = 255)
  private String email;

  @Column(length = 50)
  private String phone;

  @Column(length = 9)
  private String cep;

  @Column(length = 255)
  private String street;

  @Column(name = "address_number", length = 30)
  private String addressNumber;

  @Column(length = 255)
  private String complement;

  @Column(length = 120)
  private String neighborhood;

  @Column(length = 120)
  private String city;

  @Column(name = "state_code", length = 2)
  private String state;

  @Column(name = "bank_name", length = 120)
  private String bankName;

  @Column(name = "bank_branch", length = 30)
  private String bankBranch;

  @Column(name = "bank_account", length = 50)
  private String bankAccount;

  @Column(name = "pix_key", length = 255)
  private String pixKey;

  @Column(name = "preferred_payment_method", length = 30)
  private String preferredPaymentMethod;

  @Column(name = "default_payment_term_days")
  private Integer defaultPaymentTermDays;

  @Column(length = 1000)
  private String notes;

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

  public String getLegalName() {
    return legalName;
  }

  public void setLegalName(String legalName) {
    this.legalName = legalName;
  }

  public String getTradeName() {
    return tradeName;
  }

  public void setTradeName(String tradeName) {
    this.tradeName = tradeName;
  }

  public String getTaxDocument() {
    return taxDocument;
  }

  public void setTaxDocument(String taxDocument) {
    this.taxDocument = taxDocument;
  }

  public String getContactName() {
    return contactName;
  }

  public void setContactName(String contactName) {
    this.contactName = contactName;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public String getCep() {
    return cep;
  }

  public void setCep(String cep) {
    this.cep = cep;
  }

  public String getStreet() {
    return street;
  }

  public void setStreet(String street) {
    this.street = street;
  }

  public String getAddressNumber() {
    return addressNumber;
  }

  public void setAddressNumber(String addressNumber) {
    this.addressNumber = addressNumber;
  }

  public String getComplement() {
    return complement;
  }

  public void setComplement(String complement) {
    this.complement = complement;
  }

  public String getNeighborhood() {
    return neighborhood;
  }

  public void setNeighborhood(String neighborhood) {
    this.neighborhood = neighborhood;
  }

  public String getCity() {
    return city;
  }

  public void setCity(String city) {
    this.city = city;
  }

  public String getState() {
    return state;
  }

  public void setState(String state) {
    this.state = state;
  }

  public String getBankName() {
    return bankName;
  }

  public void setBankName(String bankName) {
    this.bankName = bankName;
  }

  public String getBankBranch() {
    return bankBranch;
  }

  public void setBankBranch(String bankBranch) {
    this.bankBranch = bankBranch;
  }

  public String getBankAccount() {
    return bankAccount;
  }

  public void setBankAccount(String bankAccount) {
    this.bankAccount = bankAccount;
  }

  public String getPixKey() {
    return pixKey;
  }

  public void setPixKey(String pixKey) {
    this.pixKey = pixKey;
  }

  public String getPreferredPaymentMethod() {
    return preferredPaymentMethod;
  }

  public void setPreferredPaymentMethod(String preferredPaymentMethod) {
    this.preferredPaymentMethod = preferredPaymentMethod;
  }

  public Integer getDefaultPaymentTermDays() {
    return defaultPaymentTermDays;
  }

  public void setDefaultPaymentTermDays(Integer defaultPaymentTermDays) {
    this.defaultPaymentTermDays = defaultPaymentTermDays;
  }

  public String getNotes() {
    return notes;
  }

  public void setNotes(String notes) {
    this.notes = notes;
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

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
