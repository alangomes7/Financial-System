package br.com.financial.customer;

import br.com.financial.shared.validation.BrazilianTaxDocuments;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CpfValidator implements ConstraintValidator<ValidCpf, String> {

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    return value == null || value.isBlank() || BrazilianTaxDocuments.isValidCpf(value.trim());
  }
}
