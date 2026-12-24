package br.com.financial.company.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
@Table(name = "companies")
public class Company {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "tax_identifier", nullable = false, length = 14)
  private String taxIdentifier;

  @Column(name = "cnpj", length = 14)
  private String cnpj;

  @Column(name = "cpf", length = 11)
  private String cpf;

  @Column(name = "ctf_number", length = 30)
  private String ctfNumber;

  @Column(name = "name", nullable = false, length = 150)
  private String name;

  @Column(name = "legal_name", length = 150)
  private String legalName;

  @Column(name = "email", nullable = false, length = 150)
  private String email;

  @Column(name = "phone", length = 20)
  private String phone;

  @Column(name = "whatsapp", length = 20)
  private String whatsapp;

  @Column(name = "website", length = 255)
  private String website;

  @Column(name = "additional_information", columnDefinition = "TEXT")
  private String additionalInformation;

  @Embedded private CompanyAddress address;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private CompanyStatus status = CompanyStatus.ACTIVE;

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
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }
}
