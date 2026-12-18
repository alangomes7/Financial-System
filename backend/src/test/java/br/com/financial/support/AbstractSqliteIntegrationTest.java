package br.com.financial.support;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.company.repository.CompanyAccountRepository;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.notification.provider.MockNotificationProvider;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reminder.repository.ReminderAttachmentRepository;
import br.com.financial.reminder.repository.ReminderDeliveryRepository;
import br.com.financial.reminder.repository.ReminderRepository;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.sale.repository.SaleItemRepository;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.settings.repository.CompanySettingsRepository;
import br.com.financial.whatsapp.repository.WebhookEventRepository;
import br.com.financial.whatsapp.repository.WhatsAppIntegrationRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"desktop", "desktop-test"})
public abstract class AbstractSqliteIntegrationTest {

  private static final Path SQLITE_ROOT_DIR;
  protected static final Path sqliteDbPath;
  protected static final Path sqliteBackupsDir;
  protected static final Path sqliteStorageDir;

  static {
    try {
      SQLITE_ROOT_DIR = Files.createTempDirectory("financial-sqlite-test-");
      sqliteDbPath = SQLITE_ROOT_DIR.resolve("nested/data/financial.db");
      sqliteBackupsDir = SQLITE_ROOT_DIR.resolve("nested/backups");
      sqliteStorageDir = SQLITE_ROOT_DIR.resolve("nested/storage");
      Runtime.getRuntime()
          .addShutdownHook(
              new Thread(
                  () -> {
                    try (Stream<Path> walk = Files.walk(SQLITE_ROOT_DIR)) {
                      walk.sorted(Comparator.reverseOrder())
                          .forEach(
                              p -> {
                                try {
                                  Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                  // best-effort cleanup on Windows
                                }
                              });
                    } catch (IOException ignored) {
                      // ignore
                    }
                  }));
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to allocate temp directory for SQLite tests", ex);
    }
  }

  @DynamicPropertySource
  static void configureSqliteProperties(DynamicPropertyRegistry registry) {
    registry.add("APP_DESKTOP_DB_PATH", () -> sqliteDbPath.toAbsolutePath().toString());
    registry.add("APP_DESKTOP_BACKUPS_DIR", () -> sqliteBackupsDir.toAbsolutePath().toString());
    registry.add("APP_STORAGE_LOCAL_BASE_DIR", () -> sqliteStorageDir.toAbsolutePath().toString());
  }

  @Autowired protected MockMvc mockMvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected JdbcTemplate jdbcTemplate;
  @Autowired protected PasswordEncoder passwordEncoder;
  @Autowired protected SystemAdminRepository systemAdminRepository;
  @Autowired protected CompanyRepository companyRepository;
  @Autowired protected CompanyAccountRepository companyAccountRepository;
  @Autowired protected CustomerRepository customerRepository;
  @Autowired protected ProductRepository productRepository;
  @Autowired protected StockMovementRepository stockMovementRepository;
  @Autowired protected SaleRepository saleRepository;
  @Autowired protected SaleItemRepository saleItemRepository;
  @Autowired protected InstallmentRepository installmentRepository;
  @Autowired protected PaymentRepository paymentRepository;
  @Autowired protected ReminderDeliveryRepository reminderDeliveryRepository;
  @Autowired protected ReminderAttachmentRepository reminderAttachmentRepository;
  @Autowired protected ReminderRepository reminderRepository;
  @Autowired protected ReservationPaymentRepository reservationPaymentRepository;
  @Autowired protected ReservationItemRepository reservationItemRepository;
  @Autowired protected ReservationRepository reservationRepository;
  @Autowired protected CompanySettingsRepository companySettingsRepository;
  @Autowired protected WebhookEventRepository webhookEventRepository;
  @Autowired protected WhatsAppIntegrationRepository whatsAppIntegrationRepository;
  @Autowired protected MockNotificationProvider mockNotificationProvider;

  @BeforeEach
  void cleanDatabase() {
    if (Files.exists(sqliteStorageDir)) {
      try (Stream<Path> walk = Files.walk(sqliteStorageDir)) {
        walk.filter(p -> !p.equals(sqliteStorageDir))
            .sorted(Comparator.reverseOrder())
            .forEach(
                p -> {
                  try {
                    Files.deleteIfExists(p);
                  } catch (IOException ignored) {
                    // ignore
                  }
                });
      } catch (IOException ignored) {
        // ignore
      }
    }
    mockNotificationProvider.reset();
    webhookEventRepository.deleteAllInBatch();
    whatsAppIntegrationRepository.deleteAllInBatch();
    reminderDeliveryRepository.deleteAllInBatch();
    reminderAttachmentRepository.deleteAllInBatch();
    reminderRepository.deleteAllInBatch();
    companySettingsRepository.deleteAllInBatch();
    paymentRepository.deleteAllInBatch();
    stockMovementRepository.deleteAllInBatch();
    installmentRepository.deleteAllInBatch();
    saleItemRepository.deleteAllInBatch();
    saleRepository.deleteAllInBatch();
    reservationPaymentRepository.deleteAllInBatch();
    reservationItemRepository.deleteAllInBatch();
    reservationRepository.deleteAllInBatch();
    productRepository.deleteAllInBatch();
    customerRepository.deleteAllInBatch();
    companyAccountRepository.deleteAllInBatch();
    companyRepository.deleteAllInBatch();
    systemAdminRepository.deleteAllInBatch();
  }

  protected SystemAdmin seedSystemAdmin(String email, String rawPassword, boolean enabled) {
    SystemAdmin admin = new SystemAdmin();
    admin.setName("Desktop Test Admin");
    admin.setEmail(email);
    admin.setPasswordHash(passwordEncoder.encode(rawPassword));
    admin.setEnabled(enabled);
    return systemAdminRepository.save(admin);
  }
}
