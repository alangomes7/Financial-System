package br.com.financial.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ReportServiceTest {

  private final UUID companyId = UUID.randomUUID();

  @Test
  void csvContainsTotalForExactlyTheFilteredRowsScopedToCompany() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForList(any(String.class), any(Object[].class)))
        .thenReturn(
            List.of(
                Map.of("date", LocalDate.of(2026, 1, 10), "amount", new BigDecimal("10.00")),
                Map.of("date", LocalDate.of(2026, 1, 11), "amount", new BigDecimal("15.50"))));

    var csv =
        new String(
            new ReportService(jdbc)
                .export(
                    companyId,
                    ReportType.SALES,
                    "csv",
                    LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 1, 31)));

    assertThat(csv).contains("\"25.50\"");
    assertThat(csv).contains("\"2\"");
    verify(jdbc)
        .queryForList(
            argThat((String sql) -> sql.contains("company_id = ?")),
            eq(new Object[] {companyId, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)}));
  }

  @Test
  void unionQueriesPassCompanyIdToBothBranches() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForList(any(String.class), any(Object[].class))).thenReturn(List.of());
    LocalDate from = LocalDate.of(2026, 2, 1);
    LocalDate to = LocalDate.of(2026, 2, 28);

    new ReportService(jdbc).export(companyId, ReportType.INCOME_EXPENSE, "csv", from, to);

    verify(jdbc)
        .queryForList(
            any(String.class), eq(new Object[] {companyId, from, to, companyId, from, to}));
  }

  @Test
  void emptyFilteredResultStillExportsZeroTotalAndRequiresCompanyId() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForList(any(String.class), any(Object[].class))).thenReturn(List.of());

    var service = new ReportService(jdbc);
    var csv =
        new String(
            service.export(
                companyId,
                ReportType.RECEIVABLES,
                "csv",
                LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 2, 28)));

    assertThat(csv).isEqualTo("record_count\n0\n");
    assertThatThrownBy(
            () ->
                service.export(
                    null,
                    ReportType.RECEIVABLES,
                    "csv",
                    LocalDate.of(2026, 2, 1),
                    LocalDate.of(2026, 2, 28)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("companyId is required");
  }

  @Test
  void payablesIncomeExpenseAndCashFlowQueriesFilterCancelledDraftAndCompensatingRows() {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForList(any(String.class), any(Object[].class))).thenReturn(List.of());
    var service = new ReportService(jdbc);
    LocalDate from = LocalDate.of(2026, 1, 1);
    LocalDate to = LocalDate.of(2026, 1, 31);

    service.export(companyId, ReportType.PAYABLES, "csv", from, to);
    service.export(companyId, ReportType.INCOME_EXPENSE, "csv", from, to);
    service.export(companyId, ReportType.CASH_FLOW, "csv", from, to);

    verify(jdbc)
        .queryForList(
            argThat((String sql) -> sql.contains("LEFT JOIN suppliers")),
            eq(new Object[] {companyId, from, to}));
    verify(jdbc)
        .queryForList(
            argThat(
                (String sql) ->
                    sql.contains("NOT IN ('DRAFT', 'CANCELLED', 'REFUNDED')")
                        && sql.contains("e.status <> 'CANCELLED'")),
            eq(new Object[] {companyId, from, to, companyId, from, to}));
    verify(jdbc)
        .queryForList(
            argThat(
                (String sql) ->
                    sql.contains("status = 'POSTED'")
                        && sql.contains("reverses_payment_id IS NOT NULL AND is_refund = FALSE")),
            eq(new Object[] {companyId, from, to}));
  }

  @Test
  void xlsxExportLeavesMissingRecordCountBlankInsteadOfWritingNullLiteral() throws Exception {
    var jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForList(any(String.class), any(Object[].class)))
        .thenReturn(
            List.of(Map.of("date", LocalDate.of(2026, 1, 10), "amount", new BigDecimal("42.00"))));

    byte[] xlsxBytes =
        new ReportService(jdbc)
            .export(
                companyId,
                ReportType.SALES,
                "xlsx",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31));

    try (var workbook =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(
            new java.io.ByteArrayInputStream(xlsxBytes))) {
      var sheet = workbook.getSheet("Report");
      var headerRow = sheet.getRow(0);
      var dataRow = sheet.getRow(1);
      int recordCountCol = -1;
      for (int i = 0; i < headerRow.getLastCellNum(); i++) {
        if ("record_count".equals(headerRow.getCell(i).getStringCellValue())) {
          recordCountCol = i;
        }
      }
      assertThat(recordCountCol).isGreaterThanOrEqualTo(0);
      assertThat(dataRow.getCell(recordCountCol).getStringCellValue()).isEmpty();
      assertThat(sheet.getRow(2).getCell(recordCountCol).getStringCellValue()).isEqualTo("1");
    }
  }
}
