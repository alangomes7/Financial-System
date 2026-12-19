package br.com.financial.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.common.validation.CtfValidator;
import br.com.financial.company.entity.Company;
import org.junit.jupiter.api.Test;

class CompanyIdentificationFormatterTest {

  @Test
  void shouldPrioritizeCnpjOverCpfAndNeverDisplayBothSimultaneously() {
    Company company = new Company();
    company.setCnpj("11222333000181");
    company.setCpf("52998224725");
    company.setTaxIdentifier("52998224725");
    company.setCtfNumber("1234567-8");

    assertThat(CompanyIdentificationFormatter.resolvePrimaryDocument(company))
        .isEqualTo("CNPJ: 11.222.333/0001-81");
    assertThat(CompanyIdentificationFormatter.formatHeaderIdentificationLine(company))
        .isEqualTo("CNPJ: 11.222.333/0001-81 · CTF: 1234567-8");
    assertThat(CompanyIdentificationFormatter.formatHeaderIdentificationLine(company))
        .doesNotContain("CPF:");
  }

  @Test
  void shouldFallbackToCpfWhenNoCnpjIsRegisteredAndOmitBlankCtf() {
    Company company = new Company();
    company.setCpf("52998224725");
    company.setTaxIdentifier("52998224725");
    company.setCtfNumber("   ");

    assertThat(CompanyIdentificationFormatter.resolvePrimaryDocument(company))
        .isEqualTo("CPF: 529.982.247-25");
    assertThat(CompanyIdentificationFormatter.resolveCtf(company)).isNull();
    assertThat(CompanyIdentificationFormatter.formatHeaderIdentificationLine(company))
        .isEqualTo("CPF: 529.982.247-25");
  }

  @Test
  void shouldOmitAllIdentificationFieldsWhenNeitherCnpjNorCpfNorValidCtfExists() {
    Company company = new Company();
    company.setName("Aviario Sem Documento");

    assertThat(CompanyIdentificationFormatter.resolvePrimaryDocument(company)).isNull();
    assertThat(CompanyIdentificationFormatter.resolveCtf(company)).isNull();
    assertThat(CompanyIdentificationFormatter.formatHeaderIdentificationLine(company)).isNull();

    // Invalid CTF is silently omitted in PDF headers rather than failing generation
    company.setCtfNumber("0000");
    assertThat(CompanyIdentificationFormatter.resolveCtf(company)).isNull();
    company.setCtfNumber("ABC-1234");
    assertThat(CompanyIdentificationFormatter.resolveCtf(company)).isNull();
  }

  @Test
  void shouldValidateOptionalCtfNumbers() {
    assertThat(CtfValidator.isValidNonBlank("1234567")).isTrue();
    assertThat(CtfValidator.isValidNonBlank("12.345.678-9")).isTrue();
    assertThat(CtfValidator.isValidNonBlank("1234/56")).isTrue();
    assertThat(CtfValidator.isValidNonBlank(null)).isFalse();
    assertThat(CtfValidator.isValidNonBlank("   ")).isFalse();
    assertThat(CtfValidator.isValidNonBlank("123")).isFalse();
    assertThat(CtfValidator.isValidNonBlank("000000")).isFalse();
    assertThat(CtfValidator.isValidNonBlank("CTF-12345")).isFalse();
  }
}
