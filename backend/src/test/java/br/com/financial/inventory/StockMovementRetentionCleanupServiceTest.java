package br.com.financial.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.inventory.config.InventoryRetentionProperties;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.inventory.service.StockMovementRetentionCleanupService;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class StockMovementRetentionCleanupServiceTest {

  private StockMovementRepository stockMovementRepository;
  private CompanyRepository companyRepository;
  private CompanySettingsService companySettingsService;
  private InventoryRetentionProperties retentionProperties;
  private Clock fixedClock;
  private StockMovementRetentionCleanupService cleanupService;

  private static final Instant FIXED_NOW = Instant.parse("2026-12-25T16:45:00Z");

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    stockMovementRepository = mock(StockMovementRepository.class);
    companyRepository = mock(CompanyRepository.class);
    companySettingsService = mock(CompanySettingsService.class);
    retentionProperties = new InventoryRetentionProperties();
    retentionProperties.setCleanupEnabled(true);
    retentionProperties.setPaidTransactionCleanupMonths(6);
    retentionProperties.setReportRetentionMonths(24);
    fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    ObjectProvider<StockMovementRetentionCleanupService> selfProvider = mock(ObjectProvider.class);
    cleanupService =
        new StockMovementRetentionCleanupService(
            stockMovementRepository,
            companyRepository,
            companySettingsService,
            retentionProperties,
            fixedClock,
            selfProvider);
    when(selfProvider.getObject()).thenReturn(cleanupService);
  }

  @Test
  void shouldCalculateCutoffsUsingConfiguredCompanyTimezone() {
    UUID companyId = UUID.randomUUID();
    ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(companyId);
    settings.setTimezone("America/Sao_Paulo");

    when(companySettingsService.resolveSettingsOrDefault(companyId)).thenReturn(settings);
    when(companySettingsService.resolveZoneId(settings)).thenReturn(saoPaulo);
    when(stockMovementRepository.deleteEligiblePaidTransactionMovementsOlderThan(
            eq(companyId), any(), eq(ReservationStatus.CANCELLED), eq(PaymentStatus.CONFIRMED)))
        .thenReturn(4);

    int deleted = cleanupService.cleanupCompanyMovements(companyId);
    assertThat(deleted).isEqualTo(4);

    Instant expectedSixMonthCutoff =
        ZonedDateTime.ofInstant(FIXED_NOW, saoPaulo).minusMonths(6).toInstant();
    verify(stockMovementRepository)
        .deleteEligiblePaidTransactionMovementsOlderThan(
            companyId,
            expectedSixMonthCutoff,
            ReservationStatus.CANCELLED,
            PaymentStatus.CONFIRMED);

    Instant expectedTwoYearCutoff =
        ZonedDateTime.ofInstant(FIXED_NOW, saoPaulo).minusMonths(24).toInstant();
    assertThat(cleanupService.resolveReportRetentionCutoff(companyId))
        .isEqualTo(expectedTwoYearCutoff);
  }

  @Test
  void shouldSkipScheduledCleanupWhenDisabled() {
    retentionProperties.setCleanupEnabled(false);

    cleanupService.scheduledCleanup();

    verify(companyRepository, never()).findAll();
    verify(stockMovementRepository, never())
        .deleteEligiblePaidTransactionMovementsOlderThan(any(), any(), any(), any());
  }

  @Test
  void shouldContinueCleaningRemainingCompaniesWhenOneCompanyFails() {
    Company companyA = new Company();
    companyA.setId(UUID.randomUUID());
    Company companyB = new Company();
    companyB.setId(UUID.randomUUID());
    when(companyRepository.findAll()).thenReturn(List.of(companyA, companyB));

    CompanySettings defaultSettings = new CompanySettings();
    defaultSettings.setTimezone("UTC");
    when(companySettingsService.resolveSettingsOrDefault(any())).thenReturn(defaultSettings);
    when(companySettingsService.resolveZoneId(defaultSettings)).thenReturn(ZoneOffset.UTC);

    when(stockMovementRepository.deleteEligiblePaidTransactionMovementsOlderThan(
            eq(companyA.getId()), any(), any(), any()))
        .thenThrow(new RuntimeException("Simulated DB failure on tenant A"));
    when(stockMovementRepository.deleteEligiblePaidTransactionMovementsOlderThan(
            eq(companyB.getId()), any(), any(), any()))
        .thenReturn(3);

    int totalDeleted = cleanupService.cleanupAllCompanies();
    assertThat(totalDeleted).isEqualTo(3);
  }
}
