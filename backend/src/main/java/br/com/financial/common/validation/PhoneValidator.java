package br.com.financial.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

public class PhoneValidator implements ConstraintValidator<ValidPhone, String> {

  private static final int MIN_DIGITS = 10;
  private static final int MAX_DIGITS = 15;
  private static final Pattern ALLOWED_CHARS = Pattern.compile("^[0-9+().\\-\\s]+$");

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      return true;
    }
    return isValidNonBlank(value);
  }

  public static boolean isValidNonBlank(String raw) {
    if (raw == null || raw.isBlank()) {
      return false;
    }
    String trimmed = raw.trim();
    if (!ALLOWED_CHARS.matcher(trimmed).matches()) {
      return false;
    }
    String digits = trimmed.replaceAll("\\D", "");
    return digits.length() >= MIN_DIGITS && digits.length() <= MAX_DIGITS;
  }
}
