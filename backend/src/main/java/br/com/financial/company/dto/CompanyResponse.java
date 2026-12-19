package br.com.financial.company.dto;

import br.com.financial.company.entity.CompanyStatus;
import java.time.Instant;
import java.util.UUID;

public record CompanyResponse(
    UUID id,
    String taxIdentifier,
    String cnpj,
    String cpf,
    String ctfNumber,
    String name,
    String email,
    String phone,
    CompanyAddressDto address,
    CompanyStatus status,
    String accountEmail,
    boolean accountEnabled,
    Instant lastLoginAt,
    Instant createdAt,
    Instant updatedAt) {

  public CompanyResponse(
      UUID id,
      String taxIdentifier,
      String name,
      String email,
      String phone,
      CompanyAddressDto address,
      CompanyStatus status,
      String accountEmail,
      boolean accountEnabled,
      Instant lastLoginAt,
      Instant createdAt,
      Instant updatedAt) {
    this(
        id,
        taxIdentifier,
        null,
        null,
        null,
        name,
        email,
        phone,
        address,
        status,
        accountEmail,
        accountEnabled,
        lastLoginAt,
        createdAt,
        updatedAt);
  }
}
