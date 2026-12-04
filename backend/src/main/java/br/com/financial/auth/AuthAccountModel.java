package br.com.financial.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
    name = "auth_accounts",
    indexes = {
      @Index(name = "idx_auth_accounts_type_active", columnList = "account_type, is_active")
    })
public class AuthAccountModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_type", nullable = false, length = 32, updatable = false)
  private AccountType accountType;

  @Column(name = "company_id", unique = true, updatable = false)
  private UUID companyId;

  @Column(name = "display_name", nullable = false, length = 255)
  private String displayName;

  @Column(name = "email", nullable = false, length = 255)
  private String email;

  @Column(name = "password_hash", nullable = false, length = 255)
  private String passwordHash;

  @Column(name = "is_active", nullable = false)
  private boolean active = true;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private Instant updatedAt;

  protected AuthAccountModel() {}

  public AuthAccountModel(
      AccountType accountType,
      UUID companyId,
      String displayName,
      String email,
      String passwordHash,
      boolean active) {
    this.accountType = accountType;
    this.companyId = companyId;
    this.displayName = displayName;
    this.email = email;
    this.passwordHash = passwordHash;
    this.active = active;
  }

  public UUID getId() {
    return id;
  }

  public AccountType getAccountType() {
    return accountType;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public void setPasswordHash(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
