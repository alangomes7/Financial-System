package br.com.financial.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

/** Validates optional IBAMA CTF (Cadastro Técnico Federal) registration numbers. */
public class CtfValidator implements ConstraintValidator<ValidCtfNumber, String> {

  private static final int MAX_LENGTH = 30;
  private static final int MIN_DIGITS = 4;
  private static final int MAX_DIGITS = 20;
  private static final Pattern ALLOWED_CHARS = Pattern.compile("^[0-9./\\-\\s]+$");

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      return true;
    }
    return isValidNonBlank(value);
  }

  public static String normalize(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return raw.trim();
  }

  public static boolean isValidNonBlank(String raw) {
    if (raw == null || raw.isBlank()) {
      return false;
    }
    String trimmed = raw.trim();
    if (trimmed.length() > MAX_LENGTH || !ALLOWED_CHARS.matcher(trimmed).matches()) {
      return false;
    }
    String digits = trimmed.replaceAll("\\D", "");
    if (digits.length() < MIN_DIGITS || digits.length() > MAX_DIGITS) {
      return false;
    }
    return !digits.matches("0+");
  }
}
