package br.com.financial.report;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ReportService {
  private final JdbcTemplate jdbc;

  public ReportService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public byte[] export(
      UUID companyId, ReportType type, String format, LocalDate from, LocalDate to) {
    if (companyId == null) {
      throw new IllegalArgumentException("companyId is required");
    }
    if (from != null && to != null && from.isAfter(to)) {
      throw new IllegalArgumentException("from must not be after to");
    }
    var start = from == null ? LocalDate.of(1900, 1, 1) : from;
    var end = to == null ? LocalDate.of(2999, 12, 31) : to;
    var rows = rows(companyId, type, start, end);
    var totals = totals(rows);
    return switch (format.toLowerCase(Locale.ROOT)) {
      case "csv" -> csv(rows, totals);
      case "xlsx" -> xlsx(rows, totals);
      case "pdf" -> SimplePdf.document(toText(type, rows, totals));
      default -> throw new IllegalArgumentException("format must be csv, xlsx, or pdf");
    };
  }

  private List<Map<String, Object>> rows(
      UUID companyId, ReportType type, LocalDate from, LocalDate to) {
    String sql =
        switch (type) {
          case RECEIVABLES ->
              "SELECT r.due_date AS due_date, c.colaborador AS party, r.status, r.original_amount AS amount, r.outstanding_amount AS outstanding FROM accounts_receivable r JOIN customers c ON c.id=r.customer_id AND c.company_id=r.company_id WHERE r.company_id = ? AND r.due_date BETWEEN ? AND ? ORDER BY r.due_date";
          case PAYABLES ->
              "SELECT p.due_date AS due_date, COALESCE(p.supplier_name, s.trade_name, s.legal_name, 'Sem fornecedor') AS party, p.status, p.original_amount AS amount, p.outstanding_amount AS outstanding FROM accounts_payable p LEFT JOIN suppliers s ON s.id=p.supplier_id AND s.company_id=p.company_id WHERE p.company_id = ? AND p.due_date BETWEEN ? AND ? ORDER BY p.due_date";
          case INCOME_EXPENSE ->
              "SELECT 'INCOME' AS kind, s.sale_date AS date, s.total_amount AS amount FROM sales s WHERE s.company_id = ? AND s.status NOT IN ('DRAFT', 'CANCELLED', 'REFUNDED') AND s.sale_date BETWEEN ? AND ? UNION ALL SELECT 'EXPENSE', e.issue_date, e.total_amount FROM expenses e WHERE e.company_id = ? AND e.status <> 'CANCELLED' AND e.issue_date BETWEEN ? AND ? ORDER BY date";
          case SALES ->
              "SELECT s.sale_date AS date, s.status, s.total_amount AS amount FROM sales s WHERE s.company_id = ? AND s.sale_date BETWEEN ? AND ? ORDER BY s.sale_date";
          case CASH_FLOW ->
              "SELECT payment_date AS date, direction, amount, status FROM payments WHERE company_id = ? AND status = 'POSTED' AND NOT (reverses_payment_id IS NOT NULL AND is_refund = FALSE) AND payment_date BETWEEN ? AND ? ORDER BY payment_date";
          case CUSTOMERS_SUPPLIERS ->
              "SELECT 'CUSTOMER' AS kind, colaborador AS name, cpf AS document FROM customers WHERE company_id = ? AND created_at::date BETWEEN ? AND ? UNION ALL SELECT 'SUPPLIER', COALESCE(trade_name,legal_name), tax_document FROM suppliers WHERE company_id = ? AND created_at::date BETWEEN ? AND ? ORDER BY name";
        };
    Object[] args =
        (type == ReportType.INCOME_EXPENSE || type == ReportType.CUSTOMERS_SUPPLIERS)
            ? new Object[] {companyId, from, to, companyId, from, to}
            : new Object[] {companyId, from, to};
    return jdbc.queryForList(sql, args);
  }

  private byte[] csv(List<Map<String, Object>> rows, Map<String, BigDecimal> totals) {
    var out = new StringBuilder();
    if (rows.isEmpty())
      return "record_count\n0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    var headers = new LinkedHashSet<>(rows.get(0).keySet());
    headers.add("record_count");
    out.append(String.join(",", headers)).append("\n");
    for (var row : rows) {
      var values = headers.stream().map(h -> csvValue(row.get(h))).toList();
      out.append(String.join(",", values)).append("\n");
    }
    out.append(totalCsvRow(headers, totals)).append("\n");
    return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }

  private String totalCsvRow(Set<String> headers, Map<String, BigDecimal> totals) {
    return headers.stream()
        .map(
            header -> {
              if (totals.containsKey(header)) return csvValue(totals.get(header));
              return csvValue("TOTAL");
            })
        .collect(java.util.stream.Collectors.joining(","));
  }

  private String csvValue(Object value) {
    if (value == null) return "";
    var s = value.toString().replace("\"", "\"\"");
    return "\"" + s + "\"";
  }

  private byte[] xlsx(List<Map<String, Object>> rows, Map<String, BigDecimal> totals) {
    try (var workbook = new XSSFWorkbook();
        var out = new ByteArrayOutputStream()) {
      var sheet = workbook.createSheet("Report");
      if (!rows.isEmpty()) {
        var headers = new ArrayList<>(rows.get(0).keySet());
        headers.add("record_count");
        var hr = sheet.createRow(0);
        for (int i = 0; i < headers.size(); i++) hr.createCell(i).setCellValue(headers.get(i));
        for (int r = 0; r < rows.size(); r++) {
          var row = sheet.createRow(r + 1);
          for (int c = 0; c < headers.size(); c++) {
            var value = rows.get(r).get(headers.get(c));
            row.createCell(c).setCellValue(value == null ? "" : String.valueOf(value));
          }
        }
        var totalRow = sheet.createRow(rows.size() + 1);
        for (int c = 0; c < headers.size(); c++) {
          var value = totals.get(headers.get(c));
          totalRow.createCell(c).setCellValue(value == null ? "TOTAL" : value.toPlainString());
        }
      }
      workbook.write(out);
      return out.toByteArray();
    } catch (Exception e) {
      throw new IllegalStateException("Could not generate XLSX", e);
    }
  }

  private String toText(
      ReportType type, List<Map<String, Object>> rows, Map<String, BigDecimal> totals) {
    var s = new StringBuilder(type + " REPORT\n");
    for (var row : rows) s.append(row).append("\n");
    s.append("TOTALS: ").append(totals).append("\nFILTERED RECORDS: ").append(rows.size());
    return s.toString();
  }

  private Map<String, BigDecimal> totals(List<Map<String, Object>> rows) {
    var totals = new LinkedHashMap<String, BigDecimal>();
    for (var row : rows) {
      for (var entry : row.entrySet()) {
        if (entry.getValue() instanceof Number number) {
          totals.merge(entry.getKey(), new BigDecimal(number.toString()), BigDecimal::add);
        }
      }
    }
    totals.put("record_count", BigDecimal.valueOf(rows.size()));
    return totals;
  }
}
