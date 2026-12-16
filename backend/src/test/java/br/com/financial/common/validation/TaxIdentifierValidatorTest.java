package br.com.financial.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TaxIdentifierValidatorTest {

  private final TaxIdentifierValidator validator = new TaxIdentifierValidator();

  @Test
  void shouldAcceptValidFormattedAndRawCpf() {
    assertThat(validator.isValid("52998224725", null)).isTrue();
    assertThat(validator.isValid("529.982.247-25", null)).isTrue();
  }

  @Test
  void shouldAcceptValidFormattedAndRawCnpj() {
    assertThat(validator.isValid("11222333000181", null)).isTrue();
    assertThat(validator.isValid("11.222.333/0001-81", null)).isTrue();
  }

  @Test
  void shouldRejectInvalidCheckDigitsAndRepeatedDigits() {
    assertThat(validator.isValid("52998224726", null)).isFalse();
    assertThat(validator.isValid("11222333000182", null)).isFalse();
    assertThat(validator.isValid("11111111111", null)).isFalse();
    assertThat(validator.isValid("00000000000000", null)).isFalse();
  }

  @Test
  void shouldRejectWrongLengths() {
    assertThat(validator.isValid("1234567890", null)).isFalse();
    assertThat(validator.isValid("123456789012", null)).isFalse();
    assertThat(validator.isValid("123456789012345", null)).isFalse();
  }

  @Test
  void shouldNormalizeDigits() {
    assertThat(TaxIdentifierValidator.normalize("11.222.333/0001-81")).isEqualTo("11222333000181");
    assertThat(TaxIdentifierValidator.normalize("529.982.247-25")).isEqualTo("52998224725");
    assertThat(TaxIdentifierValidator.normalize(null)).isEmpty();
  }
}
