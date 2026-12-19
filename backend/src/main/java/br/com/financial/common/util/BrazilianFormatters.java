package br.com.financial.common.util;

import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.customer.entity.CustomerAddress;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.util.StringUtils;

public final class BrazilianFormatters {

  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final DateTimeFormatter DATE_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);
  private static final DateTimeFormatter DATE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", PT_BR);

  private BrazilianFormatters() {}

  public static String formatCurrency(BigDecimal value) {
    BigDecimal normalized =
        value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP);
    NumberFormat nf = NumberFormat.getCurrencyInstance(PT_BR);
    nf.setMinimumFractionDigits(2);
    nf.setMaximumFractionDigits(2);
    return nf.format(normalized);
  }

  public static String formatDate(LocalDate date) {
    return date == null ? "—" : DATE_FORMATTER.format(date);
  }

  public static String formatDate(Instant instant, ZoneId zoneId) {
    if (instant == null) {
      return "—";
    }
    return DATE_FORMATTER.format(instant.atZone(zoneId).toLocalDate());
  }

  public static String formatDateTime(Instant instant, ZoneId zoneId) {
    if (instant == null) {
      return "—";
    }
    return DATE_TIME_FORMATTER.format(instant.atZone(zoneId));
  }

  public static String formatTaxIdentifier(String raw) {
    if (!StringUtils.hasText(raw)) {
      return "—";
    }
    String digits = raw.replaceAll("\\D", "");
    if (digits.length() == 11) {
      return digits.substring(0, 3)
          + "."
          + digits.substring(3, 6)
          + "."
          + digits.substring(6, 9)
          + "-"
          + digits.substring(9, 11);
    }
    if (digits.length() == 14) {
      return digits.substring(0, 2)
          + "."
          + digits.substring(2, 5)
          + "."
          + digits.substring(5, 8)
          + "/"
          + digits.substring(8, 12)
          + "-"
          + digits.substring(12, 14);
    }
    return raw.trim();
  }

  public static String formatPhone(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String digits = raw.replaceAll("\\D", "");
    if (digits.length() == 13 && digits.startsWith("55")) {
      return "+55 ("
          + digits.substring(2, 4)
          + ") "
          + digits.substring(4, 9)
          + "-"
          + digits.substring(9, 13);
    }
    if (digits.length() == 12 && digits.startsWith("55")) {
      return "+55 ("
          + digits.substring(2, 4)
          + ") "
          + digits.substring(4, 8)
          + "-"
          + digits.substring(8, 12);
    }
    if (digits.length() == 11) {
      return "("
          + digits.substring(0, 2)
          + ") "
          + digits.substring(2, 7)
          + "-"
          + digits.substring(7, 11);
    }
    if (digits.length() == 10) {
      return "("
          + digits.substring(0, 2)
          + ") "
          + digits.substring(2, 6)
          + "-"
          + digits.substring(6, 10);
    }
    return raw.trim();
  }

  public static String formatCep(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String digits = raw.replaceAll("\\D", "");
    if (digits.length() == 8) {
      return digits.substring(0, 5) + "-" + digits.substring(5, 8);
    }
    return raw.trim();
  }

  public static String formatCompanyAddress(CompanyAddress address) {
    if (address == null) {
      return null;
    }
    return joinAddressParts(
        address.getStreet(),
        address.getNumber(),
        address.getComplement(),
        address.getNeighborhood(),
        address.getCity(),
        address.getState(),
        address.getPostalCode());
  }

  public static String formatCustomerAddress(CustomerAddress address) {
    if (address == null) {
      return null;
    }
    return joinAddressParts(
        address.getStreet(),
        address.getNumber(),
        address.getComplement(),
        address.getNeighborhood(),
        address.getCity(),
        address.getState(),
        address.getPostalCode());
  }

  private static String joinAddressParts(
      String street,
      String number,
      String complement,
      String neighborhood,
      String city,
      String state,
      String postalCode) {
    List<String> parts = new ArrayList<>();

    String streetAndNumber = joinNonBlank(", ", street, number);
    if (streetAndNumber != null) {
      parts.add(streetAndNumber);
    }
    if (StringUtils.hasText(complement)) {
      parts.add(complement.trim());
    }
    if (StringUtils.hasText(neighborhood)) {
      parts.add(neighborhood.trim());
    }
    String cityAndState = joinNonBlank("/", city, state);
    if (cityAndState != null) {
      parts.add(cityAndState);
    }
    String formattedCep = formatCep(postalCode);
    if (formattedCep != null) {
      parts.add("CEP " + formattedCep);
    }

    return parts.isEmpty() ? null : String.join(" - ", parts);
  }

  private static String joinNonBlank(String delimiter, String first, String second) {
    boolean hasFirst = StringUtils.hasText(first);
    boolean hasSecond = StringUtils.hasText(second);
    if (hasFirst && hasSecond) {
      return first.trim() + delimiter + second.trim();
    }
    if (hasFirst) {
      return first.trim();
    }
    if (hasSecond) {
      return second.trim();
    }
    return null;
  }

  public static String formatRefNumber(Integer sequentialNumber, UUID fallbackId) {
    if (sequentialNumber != null && sequentialNumber > 0) {
      return String.format(Locale.ROOT, "#%03d", sequentialNumber);
    }
    if (fallbackId != null) {
      return "#" + fallbackId.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }
    return "#—";
  }

  public static String formatSaleInstallmentLabelPtBr(
      Integer saleNumber,
      UUID saleId,
      Integer installmentNumber,
      Integer totalInstallments) {
    String saleRef = "Venda " + formatRefNumber(saleNumber, saleId);
    if (installmentNumber == null) {
      return saleRef;
    }
    String totalPart = totalInstallments != null && totalInstallments > 0 ? "/" + totalInstallments : "";
    return saleRef + " — Parcela " + installmentNumber + totalPart;
  }

  public static String formatReservationInstallmentLabelPtBr(
      Integer reservationNumber,
      UUID reservationId,
      Integer installmentNumber,
      Integer totalInstallments) {
    String resRef = "Reserva " + formatRefNumber(reservationNumber, reservationId);
    if (installmentNumber == null) {
      return resRef;
    }
    String totalPart = totalInstallments != null && totalInstallments > 0 ? "/" + totalInstallments : "";
    return resRef + " — Parcela " + installmentNumber + totalPart;
  }

  public static String formatSalePaymentLabelPtBr(
      Integer saleNumber, UUID saleId, Integer paymentNumber, Integer expectedPayments) {
    String saleRef = "Venda " + formatRefNumber(saleNumber, saleId);
    if (paymentNumber == null) {
      return saleRef;
    }
    String totalPart =
        expectedPayments != null && expectedPayments > 0 ? "/" + expectedPayments : "";
    return saleRef + " — Pagamento " + paymentNumber + totalPart;
  }

  public static String formatReservationPaymentLabelPtBr(
      Integer reservationNumber,
      UUID reservationId,
      Integer paymentNumber,
      Integer expectedPayments) {
    String resRef = "Reserva " + formatRefNumber(reservationNumber, reservationId);
    if (paymentNumber == null) {
      return resRef;
    }
    String totalPart =
        expectedPayments != null && expectedPayments > 0 ? "/" + expectedPayments : "";
    return resRef + " — Pagamento " + paymentNumber + totalPart;
  }
}
