package br.com.financial.pdf;

import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.common.validation.CtfValidator;
import br.com.financial.common.validation.TaxIdentifierValidator;
import br.com.financial.company.entity.Company;
import java.util.ArrayList;
import java.util.List;

/**
 * Resolves company identification fields for PDF headers:
 *
 * <ul>
 *   <li>CNPJ takes priority over CPF; never both simultaneously.
 *   <li>If neither is present/valid, the tax identifier field is omitted completely.
 *   <li>CTF (Cadastro Técnico Federal) is optional and displayed only when present and valid.
 * </ul>
 */
public final class CompanyIdentificationFormatter {

  private CompanyIdentificationFormatter() {}

  public static String resolvePrimaryDocument(Company company) {
    if (company == null) {
      return null;
    }
    if (TaxIdentifierValidator.isValidCnpjOnly(company.getCnpj())) {
      return "CNPJ: "
          + BrazilianFormatters.formatTaxIdentifier(
              TaxIdentifierValidator.normalize(company.getCnpj()));
    }
    if (TaxIdentifierValidator.isValidCnpjOnly(company.getTaxIdentifier())) {
      return "CNPJ: "
          + BrazilianFormatters.formatTaxIdentifier(
              TaxIdentifierValidator.normalize(company.getTaxIdentifier()));
    }
    if (TaxIdentifierValidator.isValidCpfOnly(company.getCpf())) {
      return "CPF: "
          + BrazilianFormatters.formatTaxIdentifier(
              TaxIdentifierValidator.normalize(company.getCpf()));
    }
    if (TaxIdentifierValidator.isValidCpfOnly(company.getTaxIdentifier())) {
      return "CPF: "
          + BrazilianFormatters.formatTaxIdentifier(
              TaxIdentifierValidator.normalize(company.getTaxIdentifier()));
    }
    return null;
  }

  public static String resolveCtf(Company company) {
    if (company == null || !CtfValidator.isValidNonBlank(company.getCtfNumber())) {
      return null;
    }
    return "CTF: " + CtfValidator.normalize(company.getCtfNumber());
  }

  public static String formatHeaderIdentificationLine(Company company) {
    List<String> parts = new ArrayList<>(2);
    String primaryDocument = resolvePrimaryDocument(company);
    if (primaryDocument != null) {
      parts.add(primaryDocument);
    }
    String ctf = resolveCtf(company);
    if (ctf != null) {
      parts.add(ctf);
    }
    return parts.isEmpty() ? null : String.join(" · ", parts);
  }
}
