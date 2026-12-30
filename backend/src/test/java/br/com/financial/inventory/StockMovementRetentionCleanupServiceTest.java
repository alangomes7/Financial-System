package br.com.financial.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

class StockMovementRetentionCleanupServiceTest {

  private StockMovementRepository stockMovementRepository;
  private CompanyRepository companyRepository;
  private CompanySettingsService companySettingsService;
  private InventoryRetentionProperties retentionProperties;
  private Clock fixedClock;
  private ObjectProvider<StockMovementRetentionCleanupService> selfProvider;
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

    selfProvider = mock(ObjectProvider.class);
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
        .thenThrow(new DataAccessResourceFailureException("Simulated DB failure on tenant A"));
    when(stockMovementRepository.deleteEligiblePaidTransactionMovementsOlderThan(
            eq(companyB.getId()), any(), any(), any()))
        .thenReturn(3);

    RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    ProxyFactory proxyFactory = new ProxyFactory(cleanupService);
    proxyFactory.setProxyTargetClass(true);
    proxyFactory.addAdvice(
        new TransactionInterceptor(
            transactionManager, new AnnotationTransactionAttributeSource()));
    StockMovementRetentionCleanupService transactionalCleanupService =
        (StockMovementRetentionCleanupService) proxyFactory.getProxy();
    when(selfProvider.getObject()).thenReturn(transactionalCleanupService);

    Logger logger =
        (Logger) LoggerFactory.getLogger(StockMovementRetentionCleanupService.class);
    ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
    logAppender.start();
    logger.addAppender(logAppender);

    try {
      int totalDeleted = transactionalCleanupService.cleanupAllCompanies();

      assertThat(totalDeleted).isEqualTo(3);
      assertThat(transactionManager.propagationBehaviors)
          .containsExactly(
              TransactionDefinition.PROPAGATION_REQUIRES_NEW,
              TransactionDefinition.PROPAGATION_REQUIRES_NEW);
      assertThat(transactionManager.transactionOutcomes)
          .containsExactly("rollback", "commit");
      verify(stockMovementRepository)
          .deleteEligiblePaidTransactionMovementsOlderThan(
              eq(companyA.getId()), any(), any(), any());
      verify(stockMovementRepository)
          .deleteEligiblePaidTransactionMovementsOlderThan(
              eq(companyB.getId()), any(), any(), any());
      verify(selfProvider).getObject();

      assertThat(logAppender.list)
          .filteredOn(event -> event.getLevel() == Level.ERROR)
          .singleElement()
          .satisfies(
              event ->
                  assertThat(event.getFormattedMessage())
                      .contains(
                          "Stock movement retention cleanup failed for company "
                              + companyA.getId(),
                          "Simulated DB failure on tenant A"));
      assertThat(logAppender.list)
          .filteredOn(event -> event.getLevel() == Level.WARN)
          .singleElement()
          .satisfies(
              event ->
                  assertThat(event.getFormattedMessage())
                      .contains("completed with 1 failure(s); deleted 3 eligible record(s)"));
    } finally {
      logger.detachAppender(logAppender);
      logAppender.stop();
    }
  }

  private static class RecordingTransactionManager extends AbstractPlatformTransactionManager {
    private final List<Integer> propagationBehaviors = new ArrayList<>();
    private final List<String> transactionOutcomes = new ArrayList<>();

    @Override
    protected Object doGetTransaction() {
      return new Object();
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
      propagationBehaviors.add(definition.getPropagationBehavior());
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
      transactionOutcomes.add("commit");
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
      transactionOutcomes.add("rollback");
    }
  }
}
