package br.com.financial.dashboard.controller;

import br.com.financial.dashboard.dto.FinancialSummaryResponse;
import br.com.financial.dashboard.dto.InventoryReportResponse;
import br.com.financial.dashboard.dto.MonthlyFinancialReportResponse;
import br.com.financial.dashboard.dto.OverdueInstallmentResponse;
import br.com.financial.dashboard.service.DashboardReportService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class DashboardController {

  private final DashboardReportService dashboardReportService;

  @GetMapping("/financial-summary")
  public ResponseEntity<FinancialSummaryResponse> financialSummary() {
    return ResponseEntity.ok(dashboardReportService.getFinancialSummary());
  }

  @GetMapping("/overdue-installments")
  public ResponseEntity<List<OverdueInstallmentResponse>> overdueInstallments() {
    return ResponseEntity.ok(dashboardReportService.getOverdueInstallments());
  }

  @GetMapping("/monthly-report")
  public ResponseEntity<MonthlyFinancialReportResponse> monthlyReport(
      @RequestParam(required = false) Integer year) {
    return ResponseEntity.ok(dashboardReportService.getMonthlyFinancialReport(year));
  }

  @GetMapping("/inventory-report")
  public ResponseEntity<InventoryReportResponse> inventoryReport(
      @RequestParam(defaultValue = "5") int lowStockThreshold) {
    return ResponseEntity.ok(dashboardReportService.getInventoryReport(lowStockThreshold));
  }
}
