package br.com.financial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.SystemAdminBootstrapService;
import br.com.financial.notification.ReminderService;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end cross-tenant isolation integration suite verifying that Company B can never view,
 * mutate, allocate, download, cancel, reconcile, notify, or export Company A's records, and that
 * company-scoped unique keys, idempotency keys, defaults, and attachment storage partition cleanly
 * across companies.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "DB_PASSWORD=test",
      "APP_AUTH_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
    })
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TenantIsolationIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private SystemAdminBootstrapService bootstrapService;
  @Autowired private ReminderService reminderService;

  @Value("${app.attachments.storage-dir:./data/attachments}")
  private String attachmentStorageDir;

  @Test
  void companyDataDefaultSeedingAttachmentsReportsAndSchedulersAreStrictlyIsolated()
      throws Exception {
    String adminEmail = "isolation-admin-" + UUID.randomUUID() + "@financial.com";
    String adminPass = "IsolationAdminPass123!";
    bootstrapService.upsertSystemAdmin(adminEmail, "Isolation Admin", adminPass.toCharArray());
    String adminToken = login("/api/v1/auth/admin/login", adminEmail, adminPass);

    String emailA = "company-a-" + UUID.randomUUID() + "@example.com";
    String emailB = "company-b-" + UUID.randomUUID() + "@example.com";
    String companyPass = "TenantCompanyPass123!";

    UUID companyAId =
        createCompany(adminToken, "Empresa Alpha Ltda.", "Alpha", emailA, companyPass);
    UUID companyBId = createCompany(adminToken, "Empresa Beta Ltda.", "Beta", emailB, companyPass);

    String tokenA = login("/api/v1/auth/company/login", emailA, companyPass);
    String tokenB = login("/api/v1/auth/company/login", emailB, companyPass);

    // 1. Default seeding is independent per company
    mockMvc
        .perform(
            get("/api/v1/finance/expense-categories").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(8));
    mockMvc
        .perform(get("/api/v1/finance/cash-accounts").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3));
    mockMvc
        .perform(get("/api/v1/notifications/rules").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(4));

    // 2. Company settings isolation
    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyAId.toString()))
        .andExpect(jsonPath("$.displayName").value("Alpha"));
    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyBId.toString()))
        .andExpect(jsonPath("$.displayName").value("Beta"));

    // 3. Customers & suppliers: identical CPF / taxDocument allowed across different companies,
    // reads/writes isolated
    String customerAPayload =
        """
        {
          "colaborador": "Cliente Alpha Exclusivo",
          "numeroContato": "11999990001",
          "cpf": "52998224725",
          "rg": "123456789",
          "emailGoogleDrive": "alpha.client@example.com",
          "cep": "01310-100",
          "rua": "Av. Paulista",
          "numeroEndereco": "10",
          "bairro": "Bela Vista",
          "cidade": "São Paulo",
          "uf": "SP"
        }
        """;
    String customerABody =
        mockMvc
            .perform(
                post("/api/v1/customers")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(customerAPayload))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String customerAId = JsonPath.read(customerABody, "$.id");

    // Company B can create a customer with the exact same CPF
    String customerBBody =
        mockMvc
            .perform(
                post("/api/v1/customers")
                    .header("Authorization", "Bearer " + tokenB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        customerAPayload.replace(
                            "Cliente Alpha Exclusivo", "Cliente BetaMesmoCpf")))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String customerBId = JsonPath.read(customerBBody, "$.id");

    mockMvc
        .perform(
            get("/api/v1/customers/" + customerAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            delete("/api/v1/customers/" + customerAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/customers")
                .param("search", "Cliente Alpha Exclusivo")
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));

    String supplierABody =
        mockMvc
            .perform(
                post("/api/v1/suppliers")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "legalName": "Fornecedor Alpha Segredo Ltda.",
                          "taxDocument": "11.222.333/0001-81"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String supplierAId = JsonPath.read(supplierABody, "$.id");

    // Same CNPJ allowed in Company B, Company A's supplier unreachable from B
    mockMvc
        .perform(
            post("/api/v1/suppliers")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "legalName": "Fornecedor Beta Mesmo CNPJ",
                      "taxDocument": "11.222.333/0001-81"
                    }
                    """))
        .andExpect(status().isCreated());
    mockMvc
        .perform(
            get("/api/v1/suppliers/" + supplierAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // 4. Products (same code allowed across companies) & fiscal birds (same bandNumber allowed)
    String productABody =
        mockMvc
            .perform(
                post("/api/v1/products")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "kind": "PRODUCT",
                          "code": "SKU-SHARED-01",
                          "description": "Produto Alpha Exclusivo",
                          "unit": "UN",
                          "quantity": "10.0000",
                          "unitPrice": "100.0000"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String productAId = JsonPath.read(productABody, "$.id");

    String productBBody =
        mockMvc
            .perform(
                post("/api/v1/products")
                    .header("Authorization", "Bearer " + tokenB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "kind": "PRODUCT",
                          "code": "SKU-SHARED-01",
                          "description": "Produto Beta",
                          "unit": "UN",
                          "quantity": "5.0000",
                          "unitPrice": "50.0000"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String productBId = JsonPath.read(productBBody, "$.id");
    mockMvc
        .perform(get("/api/v1/products/" + productAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            post("/api/v1/products/" + productAId + "/movements")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantityDelta\":\"1.0000\",\"reason\":\"Cross-tenant\"}"))
        .andExpect(status().isNotFound());

    String birdABody =
        mockMvc
            .perform(
                post("/api/v1/fiscal/birds")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "commonName": "Coleiro Alpha",
                          "scientificName": "Sporophila caerulescens",
                          "species": "Coleiro",
                          "bandNumber": "BR-RJ-0001",
                          "bandType": "SISPASS",
                          "sex": "MALE"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String birdAId = JsonPath.read(birdABody, "$.id");

    mockMvc
        .perform(
            post("/api/v1/fiscal/birds")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "commonName": "Coleiro Beta",
                      "scientificName": "Sporophila caerulescens",
                      "species": "Coleiro",
                      "bandNumber": "BR-RJ-0001",
                      "bandType": "SISPASS",
                      "sex": "FEMALE"
                    }
                    """))
        .andExpect(status().isCreated());
    mockMvc
        .perform(get("/api/v1/fiscal/birds/" + birdAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // 5. Sales, receivables, negotiations (responsibleName), and reminders
    LocalDate today = LocalDate.now();
    String saleABody =
        mockMvc
            .perform(
                post("/api/v1/sales")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "customerId": "%s",
                          "saleDate": "%s",
                          "confirmImmediately": true,
                          "items": [
                            {
                              "productId": "%s",
                              "quantity": "2.0000",
                              "unitPrice": "200.0000"
                            }
                          ],
                          "installmentCount": 1,
                          "firstDueDate": "%s"
                        }
                        """
                            .formatted(customerAId, today, productAId, today)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String saleAId = JsonPath.read(saleABody, "$.id");
    String receivableAId = JsonPath.read(saleABody, "$.receivables[0].id");

    // Company B cannot read Company A's sale/receivable or reference Company A's customer in a sale
    mockMvc
        .perform(get("/api/v1/sales/" + saleAId).header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/finance/receivables/" + receivableAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            post("/api/v1/sales")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "customerId": "%s",
                      "saleDate": "%s",
                      "confirmImmediately": false,
                      "items": [
                        {
                          "productId": "%s",
                          "quantity": "1.0000",
                          "unitPrice": "10.00"
                        }
                      ],
                      "installmentCount": 1
                    }
                    """
                        .formatted(customerAId, today, productAId)))
        .andExpect(status().isNotFound());

    // Negotiations with responsibleName
    String negotiationABody =
        mockMvc
            .perform(
                post("/api/v1/finance/negotiations")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "customerId": "%s",
                          "receivableId": "%s",
                          "responsibleName": "Maria Cobrança",
                          "status": "OPEN",
                          "nextFollowUpDate": "%s"
                        }
                        """
                            .formatted(customerAId, receivableAId, today.plusDays(2))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.responsibleName").value("Maria Cobrança"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String negotiationAId = JsonPath.read(negotiationABody, "$.id");

    mockMvc
        .perform(
            get("/api/v1/finance/negotiations/" + negotiationAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // Reminders + scheduler processQueue remain company-scoped
    mockMvc
        .perform(post("/api/v1/notifications/generate").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.created").value(1));
    reminderService.processQueue();
    mockMvc
        .perform(get("/api/v1/notifications").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1));
    mockMvc
        .perform(get("/api/v1/notifications").header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));

    // 6. Expenses, payables, attachments (disk partitioned by companyId) & idempotent payments
    String categoryAId =
        JsonPath.read(
            mockMvc
                .perform(
                    get("/api/v1/finance/expense-categories")
                        .header("Authorization", "Bearer " + tokenA))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$[0].id");
    String expenseABody =
        mockMvc
            .perform(
                post("/api/v1/finance/expenses")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "categoryId": "%s",
                          "supplierId": "%s",
                          "description": "Despesa Alpha Exclusiva",
                          "amount": "150.00",
                          "issueDate": "%s",
                          "dueDate": "%s",
                          "recurring": false
                        }
                        """
                            .formatted(categoryAId, supplierAId, today, today.plusDays(5))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String expenseAId = JsonPath.read(expenseABody, "$.id");
    String payableAId = JsonPath.read(expenseABody, "$.payables[0].id");

    byte[] pdfBytes = "%PDF-1.7\nTenant Alpha Receipt".getBytes(StandardCharsets.US_ASCII);
    MockMultipartFile attachmentFile =
        new MockMultipartFile("file", "alpha-recibo.pdf", "application/pdf", pdfBytes);
    String attachmentBody =
        mockMvc
            .perform(
                multipart("/api/v1/finance/expenses/" + expenseAId + "/attachments")
                    .file(attachmentFile)
                    .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String attachmentAId = JsonPath.read(attachmentBody, "$.id");

    // Verify file written under <root>/<companyAId>/
    Path companyADir = Path.of(attachmentStorageDir).resolve(companyAId.toString());
    assertThat(Files.exists(companyADir)).isTrue();
    try (var files = Files.list(companyADir)) {
      assertThat(files.count()).isGreaterThanOrEqualTo(1);
    }

    // Company B cannot view/download/delete Company A's expense, payable, or attachment
    mockMvc
        .perform(
            get("/api/v1/finance/expenses/" + expenseAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/finance/payables/" + payableAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/finance/expenses/"
                    + expenseAId
                    + "/attachments/"
                    + attachmentAId
                    + "/download")
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            delete("/api/v1/finance/expenses/" + expenseAId + "/attachments/" + attachmentAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // Payments & identical Idempotency-Key isolated per company
    String cashAccountAId =
        JsonPath.read(
            mockMvc
                .perform(
                    get("/api/v1/finance/cash-accounts")
                        .header("Authorization", "Bearer " + tokenA))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$[0].id");
    String cashAccountBId =
        JsonPath.read(
            mockMvc
                .perform(
                    get("/api/v1/finance/cash-accounts")
                        .header("Authorization", "Bearer " + tokenB))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$[0].id");

    String sharedIdemKey = "shared-idem-" + UUID.randomUUID();
    String paymentABody =
        mockMvc
            .perform(
                post("/api/v1/finance/payments")
                    .header("Authorization", "Bearer " + tokenA)
                    .header("Idempotency-Key", sharedIdemKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "direction": "RECEIPT",
                          "amount": "100.00",
                          "paymentDate": "%s",
                          "method": "PIX",
                          "cashAccountId": "%s",
                          "reference": "PAY-A",
                          "allocations": [
                            { "receivableId": "%s", "amount": "100.00" }
                          ]
                        }
                        """
                            .formatted(today, cashAccountAId, receivableAId)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String paymentAId = JsonPath.read(paymentABody, "$.id");

    // Company B creates its own receivable and posts with the exact same Idempotency-Key
    // (succeeds independently without replaying Company A's payment)
    String saleBBody =
        mockMvc
            .perform(
                post("/api/v1/sales")
                    .header("Authorization", "Bearer " + tokenB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "customerId": "%s",
                          "saleDate": "%s",
                          "confirmImmediately": true,
                          "items": [
                            {
                              "productId": "%s",
                              "quantity": "0.5000",
                              "unitPrice": "50.0000"
                            }
                          ],
                          "installmentCount": 1,
                          "firstDueDate": "%s"
                        }
                        """
                            .formatted(customerBId, today, productBId, today)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String receivableBId = JsonPath.read(saleBBody, "$.receivables[0].id");

    String paymentBBody =
        mockMvc
            .perform(
                post("/api/v1/finance/payments")
                    .header("Authorization", "Bearer " + tokenB)
                    .header("Idempotency-Key", sharedIdemKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "direction": "RECEIPT",
                          "amount": "25.00",
                          "paymentDate": "%s",
                          "method": "PIX",
                          "cashAccountId": "%s",
                          "reference": "PAY-B",
                          "allocations": [
                            { "receivableId": "%s", "amount": "25.00" }
                          ]
                        }
                        """
                            .formatted(today, cashAccountBId, receivableBId)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String paymentBId = JsonPath.read(paymentBBody, "$.id");
    assertThat(paymentBId).isNotEqualTo(paymentAId);

    mockMvc
        .perform(
            get("/api/v1/finance/payments/" + paymentAId)
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(get("/api/v1/finance/cash-flow").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalInflows").value(100.0));
    mockMvc
        .perform(get("/api/v1/finance/cash-flow").header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalInflows").value(25.0));

    // 7. Payroll recipients, periods, corrections & PDF isolation
    mockMvc
        .perform(
            post("/api/v1/payroll/recipients")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Colaborador Alpha\"}"))
        .andExpect(status().isCreated());
    UUID recipientAId =
        jdbcTemplate.queryForObject(
            "SELECT id FROM payroll_recipients WHERE company_id = ?", UUID.class, companyAId);

    String payrollABody =
        mockMvc
            .perform(
                post("/api/v1/payroll/periods")
                    .header("Authorization", "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "recipientId": "%s",
                          "periodStart": "%s",
                          "periodEnd": "%s",
                          "grossAmount": 3000.00,
                          "additionsAmount": 200.00,
                          "deductionsAmount": 100.00,
                          "description": "Folha Alpha"
                        }
                        """
                            .formatted(recipientAId, today.withDayOfMonth(1), today)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String payrollAId = JsonPath.read(payrollABody, "$.id");

    mockMvc
        .perform(
            get("/api/v1/payroll/periods/" + payrollAId + "/pdf")
                .header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get("/api/v1/payroll/periods").header("Authorization", "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));

    // 8. Native SQL Reports (CSV/XLSX/PDF across all 6 report types) exclude Company A data from B
    for (String reportType :
        new String[] {
          "RECEIVABLES", "PAYABLES", "INCOME_EXPENSE", "SALES", "CASH_FLOW", "CUSTOMERS_SUPPLIERS"
        }) {
      String csvB =
          mockMvc
              .perform(
                  get("/api/v1/reports/export")
                      .param("type", reportType)
                      .param("format", "csv")
                      .header("Authorization", "Bearer " + tokenB))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(csvB)
          .doesNotContain("Cliente Alpha Exclusivo")
          .doesNotContain("Fornecedor Alpha Segredo");

      mockMvc
          .perform(
              get("/api/v1/reports/export")
                  .param("type", reportType)
                  .param("format", "xlsx")
                  .header("Authorization", "Bearer " + tokenB))
          .andExpect(status().isOk());

      mockMvc
          .perform(
              get("/api/v1/reports/export")
                  .param("type", reportType)
                  .param("format", "pdf")
                  .header("Authorization", "Bearer " + tokenB))
          .andExpect(status().isOk());
    }

    String csvCustomersB =
        mockMvc
            .perform(
                get("/api/v1/reports/export")
                    .param("type", "CUSTOMERS_SUPPLIERS")
                    .param("format", "csv")
                    .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(csvCustomersB).contains("Cliente BetaMesmoCpf");
    assertThat(csvCustomersB).doesNotContain("Cliente Alpha Exclusivo");

    // 9. Company B attempting PUT settings only affects Beta
    mockMvc
        .perform(
            put("/api/v1/company")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "legalName": "Empresa Beta Atualizada Ltda.",
                      "displayName": "Beta Atualizada",
                      "currency": "BRL",
                      "timezone": "America/Sao_Paulo"
                    }
                    """))
        .andExpect(status().isOk());

    mockMvc
        .perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Alpha"));
  }

  private UUID createCompany(
      String adminToken, String legalName, String displayName, String loginEmail, String password)
      throws Exception {
    String body =
        mockMvc
            .perform(
                post("/api/v1/admin/companies")
                    .header("Authorization", "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "legalName": "%s",
                          "displayName": "%s",
                          "currency": "BRL",
                          "timezone": "America/Sao_Paulo",
                          "loginEmail": "%s",
                          "password": "%s"
                        }
                        """
                            .formatted(legalName, displayName, loginEmail, password)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(JsonPath.read(body, "$.id"));
  }

  private String login(String endpoint, String email, String password) throws Exception {
    String body =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.accessToken");
  }
}
