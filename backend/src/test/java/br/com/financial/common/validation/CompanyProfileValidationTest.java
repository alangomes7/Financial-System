package br.com.financial.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CompanyProfileValidationTest {

  private final CnpjValidator cnpjValidator = new CnpjValidator();
  private final CpfValidator cpfValidator = new CpfValidator();
  private final CtfValidator ctfValidator = new CtfValidator();
  private final PhoneValidator phoneValidator = new PhoneValidator();

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "11222333000181", "11.222.333/0001-81", "45.997.418/0001-53"})
  void shouldAcceptValidOrBlankCnpj(String value) {
    assertThat(cnpjValidator.isValid(value, null)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"11.222.333/0001-00", "11111111111111", "52998224725", "abc"})
  void shouldRejectInvalidCnpj(String value) {
    assertThat(cnpjValidator.isValid(value, null)).isFalse();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "52998224725", "529.982.247-25", "98765432100"})
  void shouldAcceptValidOrBlankCpf(String value) {
    assertThat(cpfValidator.isValid(value, null)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"52998224724", "11111111111", "11222333000181", "invalid"})
  void shouldRejectInvalidCpf(String value) {
    assertThat(cpfValidator.isValid(value, null)).isFalse();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "1234", "1234567-8", "12.345.678/9012-34"})
  void shouldAcceptValidOrBlankCtf(String value) {
    assertThat(ctfValidator.isValid(value, null)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"123", "000000", "ABC-1234", "123456789012345678901"})
  void shouldRejectInvalidCtf(String value) {
    assertThat(ctfValidator.isValid(value, null)).isFalse();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "   ",
        "1133334444",
        "11999998888",
        "(11) 99999-8888",
        "+55 11 99999-8888",
        "+55 (11) 99999-8888",
        "+5511999998888"
      })
  void shouldAcceptValidOrBlankPhone(String value) {
    assertThat(phoneValidator.isValid(value, null)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345", "123456789", "1234567890123456", "abc", "(11) 99999-ABCD"})
  void shouldRejectInvalidPhone(String value) {
    assertThat(phoneValidator.isValid(value, null)).isFalse();
  }

  @Test
  void shouldExposePhoneNonBlankHelper() {
    assertThat(PhoneValidator.isValidNonBlank(null)).isFalse();
    assertThat(PhoneValidator.isValidNonBlank("   ")).isFalse();
    assertThat(PhoneValidator.isValidNonBlank("+55 (11) 98888-7777")).isTrue();
  }
}
