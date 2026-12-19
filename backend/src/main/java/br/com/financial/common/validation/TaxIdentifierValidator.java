package br.com.financial.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class TaxIdentifierValidator implements ConstraintValidator<ValidTaxIdentifier, String> {

  private static final int[] CNPJ_FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
  private static final int[] CNPJ_SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      return true;
    }
    return isValid(value);
  }

  public static String normalize(String raw) {
    if (raw == null) {
      return "";
    }
    return raw.replaceAll("\\D", "");
  }

  public static boolean isValid(String raw) {
    String digits = normalize(raw);
    if (digits.length() == 11) {
      return isValidCpf(digits);
    }
    if (digits.length() == 14) {
      return isValidCnpj(digits);
    }
    return false;
  }

  public static boolean isValidCpfOnly(String raw) {
    String digits = normalize(raw);
    return digits.length() == 11 && isValidCpf(digits);
  }

  public static boolean isValidCnpjOnly(String raw) {
    String digits = normalize(raw);
    return digits.length() == 14 && isValidCnpj(digits);
  }

  private static boolean isValidCpf(String digits) {
    if (allDigitsEqual(digits)) {
      return false;
    }
    int firstCheck = calculateCpfDigit(digits, 9, 10);
    int secondCheck = calculateCpfDigit(digits, 10, 11);
    return firstCheck == Character.getNumericValue(digits.charAt(9))
        && secondCheck == Character.getNumericValue(digits.charAt(10));
  }

  private static int calculateCpfDigit(String digits, int length, int initialWeight) {
    int sum = 0;
    for (int i = 0; i < length; i++) {
      sum += Character.getNumericValue(digits.charAt(i)) * (initialWeight - i);
    }
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static boolean isValidCnpj(String digits) {
    if (allDigitsEqual(digits)) {
      return false;
    }
    int firstCheck = calculateCnpjDigit(digits, CNPJ_FIRST_WEIGHTS);
    int secondCheck = calculateCnpjDigit(digits, CNPJ_SECOND_WEIGHTS);
    return firstCheck == Character.getNumericValue(digits.charAt(12))
        && secondCheck == Character.getNumericValue(digits.charAt(13));
  }

  private static int calculateCnpjDigit(String digits, int[] weights) {
    int sum = 0;
    for (int i = 0; i < weights.length; i++) {
      sum += Character.getNumericValue(digits.charAt(i)) * weights[i];
    }
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static boolean allDigitsEqual(String digits) {
    char first = digits.charAt(0);
    for (int i = 1; i < digits.length(); i++) {
      if (digits.charAt(i) != first) {
        return false;
      }
    }
    return true;
  }
}
