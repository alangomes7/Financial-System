package br.com.financial.pdf.design;

import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.pdf.CompanyIdentificationFormatter;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * Resolves {@code {{company.*}}, {{document.*}}, and {{page.*}}} placeholders safely into their
 * actual rendered values, gracefully stripping missing/unknown variables and orphaned delimiters so
 * generated PDFs never display raw template syntax.
 */
public final class PdfTokenResolver {

  private static final Pattern TOKEN = Pattern.compile("\\{\\{\\s*([^{}]*?)\\s*}}");
  private static final Pattern UNCLOSED_TOKEN = Pattern.compile("\\{\\{\\s*[a-zA-Z0-9_.]*");
  private static final Pattern STRAY_BRACES = Pattern.compile("\\{\\{|}}");

  private PdfTokenResolver() {}

  public static Map<String, String> buildContext(
      Company company,
      String docTitle,
      String docSubtitle,
      Instant generatedAt,
      ZoneId zoneId,
      Integer pageNumber,
      Integer pageTotal) {
    Map<String, String> map = new LinkedHashMap<>();
    if (company != null) {
      putWithAliases(map, "company.name", safe(company.getName()));
      putWithAliases(map, "company.legal_name", safe(company.getLegalName()));

      String idLine = CompanyIdentificationFormatter.formatHeaderIdentificationLine(company);
      String rawTax =
          StringUtils.hasText(company.getTaxIdentifier())
              ? BrazilianFormatters.formatTaxIdentifier(company.getTaxIdentifier())
              : "";
      putWithAliases(
          map, "company.tax_identifier", safe(idLine != null ? idLine : rawTax));

      String cnpj =
          StringUtils.hasText(company.getCnpj())
              ? BrazilianFormatters.formatTaxIdentifier(company.getCnpj())
              : (digitsLen(company.getTaxIdentifier()) == 14
                  ? BrazilianFormatters.formatTaxIdentifier(company.getTaxIdentifier())
                  : "");
      String cpf =
          StringUtils.hasText(company.getCpf())
              ? BrazilianFormatters.formatTaxIdentifier(company.getCpf())
              : (digitsLen(company.getTaxIdentifier()) == 11
                  ? BrazilianFormatters.formatTaxIdentifier(company.getTaxIdentifier())
                  : "");
      String ctf = safe(company.getCtfNumber());

      putWithAliases(map, "company.cnpj", safe(cnpj));
      putWithAliases(map, "company.cpf", safe(cpf));
      putWithAliases(map, "company.ctf_number", ctf);
      map.put("company.ctf", ctf);
      putWithAliases(map, "company.email", safe(company.getEmail()));
      putWithAliases(map, "company.phone", safe(BrazilianFormatters.formatPhone(company.getPhone())));
      putWithAliases(
          map, "company.whatsapp", safe(BrazilianFormatters.formatPhone(company.getWhatsapp())));
      putWithAliases(map, "company.website", safe(company.getWebsite()));
      putWithAliases(
          map, "company.additional_information", safe(company.getAdditionalInformation()));
      map.put("company.additional_info", safe(company.getAdditionalInformation()));

      CompanyAddress addr = company.getAddress();
      if (addr != null) {
        putWithAliases(
            map, "company.address", safe(BrazilianFormatters.formatCompanyAddress(addr)));
        putWithAliases(map, "company.street", safe(addr.getStreet()));
        putWithAliases(map, "company.number", safe(addr.getNumber()));
        putWithAliases(map, "company.complement", safe(addr.getComplement()));
        putWithAliases(map, "company.neighborhood", safe(addr.getNeighborhood()));
        putWithAliases(map, "company.city", safe(addr.getCity()));
        putWithAliases(map, "company.state", safe(addr.getState()));
        String cep = safe(BrazilianFormatters.formatCep(addr.getPostalCode()));
        putWithAliases(map, "company.postal_code", cep);
        map.put("company.cep", cep);
        map.put("company.zip", cep);
      } else {
        putWithAliases(map, "company.address", "");
        putWithAliases(map, "company.street", "");
        putWithAliases(map, "company.number", "");
        putWithAliases(map, "company.complement", "");
        putWithAliases(map, "company.neighborhood", "");
        putWithAliases(map, "company.city", "");
        putWithAliases(map, "company.state", "");
        putWithAliases(map, "company.postal_code", "");
        map.put("company.cep", "");
        map.put("company.zip", "");
      }
    }

    putWithAliases(map, "document.title", safe(docTitle));
    putWithAliases(map, "document.subtitle", safe(docSubtitle));
    String formattedDate =
        generatedAt != null && zoneId != null
            ? BrazilianFormatters.formatDateTime(generatedAt, zoneId)
            : "";
    putWithAliases(map, "document.date", safe(formattedDate));
    putWithAliases(map, "document.generated_at", safe(formattedDate));

    String pageNum = pageNumber != null ? String.valueOf(pageNumber) : "";
    String pageTot = pageTotal != null ? String.valueOf(pageTotal) : "";
    putWithAliases(map, "page.number", pageNum);
    putWithAliases(map, "page.total", pageTot);
    return map;
  }

  public static String resolve(String template, Map<String, String> context) {
    if (!StringUtils.hasText(template)) {
      return "";
    }
    Map<String, String> safeContext = context != null ? context : Map.of();
    String normalized = template.replace("\r\n", "\n").replace("\r", "\n");
    String[] lines = normalized.split("\n", -1);
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < lines.length; i++) {
      String resolvedLine = resolveLine(lines[i], safeContext);
      if (!resolvedLine.isEmpty()) {
        if (out.length() > 0) {
          out.append('\n');
        }
        out.append(resolvedLine);
      }
    }
    return out.toString().trim();
  }

  private static String resolveLine(String line, Map<String, String> context) {
    if (!StringUtils.hasText(line)) {
      return "";
    }
    Matcher matcher = TOKEN.matcher(line);
    StringBuilder sb = new StringBuilder();
    while (matcher.find()) {
      String rawKey = matcher.group(1);
      String replacement = lookupValue(rawKey, context);
      matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
    }
    matcher.appendTail(sb);

    String withoutUnclosed = UNCLOSED_TOKEN.matcher(sb.toString()).replaceAll("");
    String cleaned = STRAY_BRACES.matcher(withoutUnclosed).replaceAll("");
    return cleaned
        .replaceAll("(?:\\s*[·|]\\s*){2,}", " · ")
        .replaceAll("^\\s*[·\\-|]+\\s*", "")
        .replaceAll("\\s*[·\\-|]+\\s*$", "")
        .replaceAll(" {2,}", " ")
        .trim();
  }

  private static String lookupValue(String rawKey, Map<String, String> context) {
    if (!StringUtils.hasText(rawKey)) {
      return "";
    }
    String trimmed = rawKey.trim();
    String direct = context.get(trimmed);
    if (direct != null) {
      return direct;
    }
    String lower = trimmed.toLowerCase(Locale.ROOT);
    String byLower = context.get(lower);
    if (byLower != null) {
      return byLower;
    }
    String snake = camelToSnake(trimmed).toLowerCase(Locale.ROOT);
    String bySnake = context.get(snake);
    if (bySnake != null) {
      return bySnake;
    }
    if (!lower.contains(".")) {
      String companyPrefixed = context.get("company." + snake);
      if (companyPrefixed != null) {
        return companyPrefixed;
      }
    }
    return "";
  }

  private static void putWithAliases(Map<String, String> map, String snakeKey, String value) {
    String normalizedKey = snakeKey.toLowerCase(Locale.ROOT);
    map.put(normalizedKey, value);
    String camelKey = snakeToCamel(normalizedKey);
    if (!camelKey.equals(normalizedKey)) {
      map.put(camelKey, value);
      map.put(camelKey.toLowerCase(Locale.ROOT), value);
    }
  }

  private static String snakeToCamel(String input) {
    StringBuilder sb = new StringBuilder(input.length());
    boolean upperNext = false;
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (c == '_') {
        upperNext = true;
      } else if (upperNext) {
        sb.append(Character.toUpperCase(c));
        upperNext = false;
      } else {
        sb.append(c);
      }
    }
    return sb.toString();
  }

  private static String camelToSnake(String input) {
    StringBuilder sb = new StringBuilder(input.length() + 4);
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (Character.isUpperCase(c) && i > 0 && input.charAt(i - 1) != '.' && input.charAt(i - 1) != '_') {
        sb.append('_');
      }
      sb.append(Character.toLowerCase(c));
    }
    return sb.toString();
  }

  private static int digitsLen(String raw) {
    return raw == null ? 0 : raw.replaceAll("\\D", "").length();
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }
}
