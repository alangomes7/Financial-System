package br.com.financial.support;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.company.repository.CompanyAccountRepository;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.pdf.design.CompanyPdfSettingsRepository;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.repository.ReservationStatusHistoryRepository;
import br.com.financial.settings.repository.CompanySettingsRepository;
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
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

  protected static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("finance_test_db")
          .withUsername("finance_test")
          .withPassword("finance_test");

  protected static final Path STORAGE_TEST_DIR;

  static {
    POSTGRES.start();
    try {
      STORAGE_TEST_DIR = Files.createTempDirectory("financial-pg-storage-test-");
      Runtime.getRuntime()
          .addShutdownHook(
              new Thread(() -> deleteDirectoryRecursively(STORAGE_TEST_DIR)));
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to allocate temp storage directory", ex);
    }
  }

  @DynamicPropertySource
  static void configurePostgresProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("app.storage.local-base-dir", () -> STORAGE_TEST_DIR.toAbsolutePath().toString());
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
  @Autowired protected ReservationPaymentRepository reservationPaymentRepository;
  @Autowired protected ReservationInstallmentRepository reservationInstallmentRepository;
  @Autowired protected ReservationItemRepository reservationItemRepository;
  @Autowired protected ReservationStatusHistoryRepository reservationStatusHistoryRepository;
  @Autowired protected ReservationRepository reservationRepository;
  @Autowired protected CompanyPdfSettingsRepository companyPdfSettingsRepository;
  @Autowired protected CompanySettingsRepository companySettingsRepository;

  @BeforeEach
  void cleanDatabase() {
    deleteDirectoryContents(STORAGE_TEST_DIR);
    companyPdfSettingsRepository.deleteAllInBatch();
    companySettingsRepository.deleteAllInBatch();
    jdbcTemplate.execute("DELETE FROM payment_reconciliation_adjustments");
    jdbcTemplate.execute("DELETE FROM customer_credit_applications");
    jdbcTemplate.execute("DELETE FROM customer_credits");
    jdbcTemplate.execute("DELETE FROM customer_debits");
    stockMovementRepository.deleteAllInBatch();
    reservationPaymentRepository.deleteAllInBatch();
    reservationInstallmentRepository.deleteAllInBatch();
    reservationItemRepository.deleteAllInBatch();
    reservationStatusHistoryRepository.deleteAllInBatch();
    reservationRepository.deleteAllInBatch();
    productRepository.deleteAllInBatch();
    customerRepository.deleteAllInBatch();
    companyAccountRepository.deleteAllInBatch();
    companyRepository.deleteAllInBatch();
    systemAdminRepository.deleteAllInBatch();
  }

  protected SystemAdmin seedSystemAdmin(String email, String rawPassword, boolean enabled) {
    SystemAdmin admin = new SystemAdmin();
    admin.setName("Test System Admin");
    admin.setEmail(email);
    admin.setPasswordHash(passwordEncoder.encode(rawPassword));
    admin.setEnabled(enabled);
    return systemAdminRepository.save(admin);
  }

  protected static void deleteDirectoryContents(Path root) {
    if (root == null || !Files.exists(root)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(root)) {
      walk.filter(p -> !p.equals(root))
          .sorted(Comparator.reverseOrder())
          .forEach(
              p -> {
                try {
                  Files.deleteIfExists(p);
                } catch (IOException ignored) {
                  // best-effort cleanup
                }
              });
    } catch (IOException ignored) {
      // ignore
    }
  }

  private static void deleteDirectoryRecursively(Path root) {
    deleteDirectoryContents(root);
    try {
      Files.deleteIfExists(root);
    } catch (IOException ignored) {
      // ignore
    }
  }
}
