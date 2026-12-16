package br.com.financial.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CpfValidatorTest {

  private final CpfValidator validator = new CpfValidator();

  @Test
  void shouldAcceptValidFormattedAndRawCpf() {
    assertThat(validator.isValid("52998224725", null)).isTrue();
    assertThat(validator.isValid("529.982.247-25", null)).isTrue();
    assertThat(validator.isValid("11144477735", null)).isTrue();
  }

  @Test
  void shouldRejectCnpjEvenWhenValidTaxIdentifier() {
    assertThat(validator.isValid("11222333000181", null)).isFalse();
    assertThat(validator.isValid("11.222.333/0001-81", null)).isFalse();
  }

  @Test
  void shouldRejectInvalidCpfCheckDigitsRepeatedDigitsAndBadLength() {
    assertThat(validator.isValid("52998224726", null)).isFalse();
    assertThat(validator.isValid("11111111111", null)).isFalse();
    assertThat(validator.isValid("1234567890", null)).isFalse();
    assertThat(validator.isValid("123456789012", null)).isFalse();
  }

  @Test
  void shouldAllowNullOrBlankSoNotBlankHandlesPresence() {
    assertThat(validator.isValid(null, null)).isTrue();
    assertThat(validator.isValid("", null)).isTrue();
    assertThat(validator.isValid("   ", null)).isTrue();
  }
}
