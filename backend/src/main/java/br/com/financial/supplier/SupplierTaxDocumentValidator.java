package br.com.financial.supplier;

import br.com.financial.shared.validation.BrazilianTaxDocuments;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;

public class SupplierTaxDocumentValidator
    implements ConstraintValidator<ValidSupplierTaxDocument, String> {

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      return true;
    }

    return BrazilianTaxDocuments.isValidCpf(value.trim())
        || BrazilianTaxDocuments.isValidCnpj(value.trim().toUpperCase(Locale.ROOT));
  }
}
