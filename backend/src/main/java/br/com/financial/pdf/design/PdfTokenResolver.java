package br.com.financial.pdf.design;

import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.pdf.CompanyIdentificationFormatter;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/** Resolves {{company.*}}, {{document.*}}, and {{page.*}} placeholders safely. */
public final class PdfTokenResolver {

  private static final Pattern TOKEN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.]+)\\s*}}");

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
      map.put("company.name", safe(company.getName()));
      map.put("company.legal_name", safe(company.getLegalName()));
      String idLine = CompanyIdentificationFormatter.formatHeaderIdentificationLine(company);
      map.put("company.tax_identifier", safe(idLine != null ? idLine : company.getTaxIdentifier()));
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
      map.put("company.cnpj", safe(cnpj));
      map.put("company.cpf", safe(cpf));
      map.put("company.email", safe(company.getEmail()));
      map.put("company.phone", safe(BrazilianFormatters.formatPhone(company.getPhone())));
      map.put("company.whatsapp", safe(BrazilianFormatters.formatPhone(company.getWhatsapp())));
      map.put("company.website", safe(company.getWebsite()));
      map.put("company.additional_information", safe(company.getAdditionalInformation()));
      CompanyAddress addr = company.getAddress();
      if (addr != null) {
        map.put("company.address", safe(BrazilianFormatters.formatCompanyAddress(addr)));
        map.put("company.city", safe(addr.getCity()));
        map.put("company.state", safe(addr.getState()));
        map.put("company.postal_code", safe(addr.getPostalCode()));
      } else {
        map.put("company.address", "");
        map.put("company.city", "");
        map.put("company.state", "");
        map.put("company.postal_code", "");
      }
    }
    map.put("document.title", safe(docTitle));
    map.put("document.subtitle", safe(docSubtitle));
    map.put(
        "document.date",
        generatedAt != null && zoneId != null
            ? BrazilianFormatters.formatDateTime(generatedAt, zoneId)
            : "");
    map.put("page.number", pageNumber != null ? String.valueOf(pageNumber) : "");
    map.put("page.total", pageTotal != null ? String.valueOf(pageTotal) : "");
    return map;
  }

  public static String resolve(String template, Map<String, String> context) {
    if (!StringUtils.hasText(template)) {
      return "";
    }
    String normalized = template.replace("\r\n", "\n").replace("\r", "\n");
    String[] lines = normalized.split("\n", -1);
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        out.append('\n');
      }
      out.append(resolveLine(lines[i], context));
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
      String key = matcher.group(1);
      String replacement = context.getOrDefault(key, "");
      matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
    }
    matcher.appendTail(sb);
    return sb.toString()
        .replaceAll("\\s*·\\s*·\\s*", " · ")
        .replaceAll("^\\s*[·\\-|]+\\s*", "")
        .replaceAll("\\s*[·\\-|]+\\s*$", "")
        .trim();
  }

  private static int digitsLen(String raw) {
    return raw == null ? 0 : raw.replaceAll("\\D", "").length();
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }
}
