package br.com.financial.inventory.service;

import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.inventory.config.InventoryRetentionProperties;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Automated retention and cleanup service for stock movements.
 *
 * <p>Deletes stock movement records older than the configured cleanup threshold (default: 6 months)
 * ONLY when linked to a non-cancelled sale/reservation whose confirmed payments cover the agreed
 * total amount (fully paid). Never modifies product stock quantities or deletes sales,
 * reservations, payments, or products.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockMovementRetentionCleanupService {

  private final StockMovementRepository stockMovementRepository;
  private final CompanyRepository companyRepository;
  private final CompanySettingsService companySettingsService;
  private final InventoryRetentionProperties retentionProperties;
  private final Clock clock;
  private final ObjectProvider<StockMovementRetentionCleanupService> selfProvider;

  @Scheduled(cron = "${app.inventory.retention.cleanup-cron:0 30 2 * * *}", zone = "UTC")
  public void scheduledCleanup() {
    if (!retentionProperties.isCleanupEnabled()) {
      return;
    }
    try {
      int totalDeleted = cleanupAllCompanies();
      log.info(
          "Scheduled stock movement retention cleanup completed: deleted {} eligible movement record(s)",
          totalDeleted);
    } catch (Exception ex) {
      log.error("Scheduled stock movement retention cleanup failed: {}", ex.getMessage(), ex);
    }
  }

  public int cleanupAllCompanies() {
    List<Company> companies = companyRepository.findAll();
    if (companies.isEmpty()) {
      log.info("Stock movement retention cleanup finished: 0 companies found, 0 records deleted");
      return 0;
    }

    StockMovementRetentionCleanupService self = selfProvider.getObject();
    int totalDeleted = 0;
    int failures = 0;

    for (Company company : companies) {
      try {
        totalDeleted += self.cleanupCompanyMovements(company.getId());
      } catch (Exception ex) {
        failures++;
        log.error(
            "Stock movement retention cleanup failed for company {}: {}",
            company.getId(),
            ex.getMessage(),
            ex);
      }
    }

    if (failures > 0) {
      log.warn(
          "Stock movement retention cleanup completed with {} failure(s); deleted {} eligible record(s)",
          failures,
          totalDeleted);
    } else {
      log.info(
          "Stock movement retention cleanup deleted {} eligible record(s) across {} company(ies)",
          totalDeleted,
          companies.size());
    }
    return totalDeleted;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public int cleanupCompanyMovements(UUID companyId) {
    ZoneId zoneId = resolveCompanyZone(companyId);
    int months = Math.max(1, retentionProperties.getPaidTransactionCleanupMonths());
    Instant cutoff = calculateMonthsAgoCutoff(Instant.now(clock), zoneId, months);
    int deleted =
        stockMovementRepository.deleteEligiblePaidTransactionMovementsOlderThan(
            companyId, cutoff, ReservationStatus.CANCELLED, PaymentStatus.CONFIRMED);
    if (deleted > 0) {
      log.info(
          "Deleted {} eligible stock movement(s) older than {} months (cutoff={}, timezone={}) for company {}",
          deleted,
          months,
          cutoff,
          zoneId,
          companyId);
    }
    return deleted;
  }

  public Instant resolveReportRetentionCutoff(UUID companyId) {
    ZoneId zoneId = resolveCompanyZone(companyId);
    int months = Math.max(1, retentionProperties.getReportRetentionMonths());
    return calculateMonthsAgoCutoff(Instant.now(clock), zoneId, months);
  }

  public ZoneId resolveCompanyZone(UUID companyId) {
    try {
      CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
      return companySettingsService.resolveZoneId(settings);
    } catch (RuntimeException ignored) {
      return clock.getZone();
    }
  }

  public static Instant calculateMonthsAgoCutoff(Instant referenceInstant, ZoneId zoneId, int months) {
    ZoneId effectiveZone = zoneId != null ? zoneId : ZoneId.of("UTC");
    return ZonedDateTime.ofInstant(referenceInstant, effectiveZone).minusMonths(months).toInstant();
  }
}
