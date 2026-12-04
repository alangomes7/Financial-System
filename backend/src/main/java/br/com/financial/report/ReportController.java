package br.com.financial.report;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import java.time.LocalDate;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasRole('COMPANY')")
public class ReportController {
  private final ReportService service;
  private final PrincipalResolver principalResolver;

  public ReportController(ReportService service, PrincipalResolver principalResolver) {
    this.service = service;
    this.principalResolver = principalResolver;
  }

  @GetMapping("/export")
  public ResponseEntity<byte[]> export(
      @RequestParam ReportType type,
      @RequestParam(defaultValue = "csv") String format,
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to,
      Authentication auth) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(auth);
    byte[] body = service.export(principal.companyId(), type, format, from, to);
    MediaType media =
        switch (format.toLowerCase()) {
          case "pdf" -> MediaType.APPLICATION_PDF;
          case "xlsx" ->
              MediaType.parseMediaType(
                  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
          default -> MediaType.parseMediaType("text/csv");
        };
    return ResponseEntity.ok()
        .contentType(media)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=" + type.name().toLowerCase() + "-report." + format.toLowerCase())
        .body(body);
  }
}
