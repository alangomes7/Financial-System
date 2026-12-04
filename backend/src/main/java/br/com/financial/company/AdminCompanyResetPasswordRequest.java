package br.com.financial.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminCompanyResetPasswordRequest(
    @NotBlank @Size(min = 12, max = 256) String password) {
  @Override
  public String toString() {
    return "AdminCompanyResetPasswordRequest[password=[REDACTED]]";
  }
}
