package br.com.financial.shared.validation;

public final class BrazilianTaxDocuments {

  private BrazilianTaxDocuments() {}

  public static boolean isValidCpf(String value) {
    if (value == null || !value.matches("\\d{11}|\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}")) {
      return false;
    }

    String digits = value.replaceAll("[.-]", "");
    if (hasRepeatedCharacters(digits)) {
      return false;
    }

    return digits.charAt(9) - '0' == calculateCpfCheckDigit(digits, 9)
        && digits.charAt(10) - '0' == calculateCpfCheckDigit(digits, 10);
  }

  public static boolean isValidCnpj(String value) {
    if (value == null
        || !value.matches(
            "(?:\\d{14}|\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2}|[A-Za-z0-9]{12}\\d{2}|[A-Za-z0-9]{2}\\.[A-Za-z0-9]{3}\\.[A-Za-z0-9]{3}/[A-Za-z0-9]{4}-\\d{2})")) {
      return false;
    }

    String normalized = value.replaceAll("[./-]", "").toUpperCase(java.util.Locale.ROOT);
    if (hasRepeatedCharacters(normalized)) {
      return false;
    }

    int firstDigit = calculateCnpjCheckDigit(normalized.substring(0, 12), 2);
    int secondDigit = calculateCnpjCheckDigit(normalized.substring(0, 12) + firstDigit, 2);
    return normalized.charAt(12) - '0' == firstDigit && normalized.charAt(13) - '0' == secondDigit;
  }

  private static int calculateCpfCheckDigit(String digits, int length) {
    int sum = 0;
    for (int index = 0; index < length; index++) {
      sum += (digits.charAt(index) - '0') * (length + 1 - index);
    }
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static int calculateCnpjCheckDigit(String body, int finalWeight) {
    int sum = 0;
    int weight = finalWeight;
    for (int index = body.length() - 1; index >= 0; index--) {
      sum += cnpjCharacterValue(body.charAt(index)) * weight;
      weight = weight == 9 ? 2 : weight + 1;
    }
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static int cnpjCharacterValue(char character) {
    return character - '0';
  }

  private static boolean hasRepeatedCharacters(String value) {
    return value.chars().distinct().count() == 1;
  }
}
