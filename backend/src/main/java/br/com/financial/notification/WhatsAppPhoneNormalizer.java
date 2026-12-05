package br.com.financial.notification;

import br.com.financial.shared.exceptions.InvalidRequestException;

public final class WhatsAppPhoneNormalizer {

  private WhatsAppPhoneNormalizer() {}

  public static String normalize(String rawPhone, String defaultCountryCode) {
    if (rawPhone == null || rawPhone.isBlank()) {
      throw new InvalidRequestException(
          "O cliente não possui número de WhatsApp/telefone cadastrado.");
    }
    String digits = rawPhone.replaceAll("\\D", "");
    if (digits.startsWith("00") && digits.length() > 2) {
      digits = digits.substring(2);
    }
    if (digits.length() == 12 && digits.startsWith("0")) {
      digits = digits.substring(1);
    }
    String countryCode =
        defaultCountryCode == null || defaultCountryCode.isBlank()
            ? "55"
            : defaultCountryCode.replaceAll("\\D", "");
    if ((digits.length() == 10 || digits.length() == 11) && !countryCode.isBlank()) {
      digits = countryCode + digits;
    }
    if (digits.length() < 10 || digits.length() > 15) {
      throw new InvalidRequestException(
          "Número de WhatsApp inválido para envio: informe DDD e número válidos.");
    }
    return digits;
  }

  public static String tryNormalize(String rawPhone, String defaultCountryCode) {
    if (rawPhone == null || rawPhone.isBlank()) {
      return null;
    }
    try {
      return normalize(rawPhone, defaultCountryCode);
    } catch (InvalidRequestException ex) {
      return null;
    }
  }
}
