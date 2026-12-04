package br.com.financial.company;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminCompanyCreateRequest(
    @NotBlank @Size(max = 255) String legalName,
    @NotBlank @Size(max = 150) String displayName,
    @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
    @NotBlank @Size(max = 64) String timezone,
    @Email @Size(max = 255) String contactEmail,
    @Size(max = 50) String contactPhone,
    @Size(max = 500) String contactAddress,
    @NotBlank @Email @Size(max = 255) String loginEmail,
    @NotBlank @Size(min = 12, max = 256) String password) {
  @Override
  public String toString() {
    return "AdminCompanyCreateRequest[legalName="
        + legalName
        + ", displayName="
        + displayName
        + ", loginEmail="
        + loginEmail
        + ", password=[REDACTED]]";
  }
}
