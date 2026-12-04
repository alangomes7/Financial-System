package br.com.financial.product;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Units supported by the MVP catalog. Codes are stored uppercase. */
public enum ProductUnit {
  UN,
  KG,
  G,
  L,
  ML,
  M,
  CM,
  HR,
  HOUR,
  DAY,
  MONTH,
  SERV,
  KIT,
  BOX,
  PACK;

  public static boolean isSupported(String value) {
    try {
      valueOf(value.trim().toUpperCase(Locale.ROOT));
      return true;
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }

  public static String supportedCodes() {
    return Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "));
  }
}
