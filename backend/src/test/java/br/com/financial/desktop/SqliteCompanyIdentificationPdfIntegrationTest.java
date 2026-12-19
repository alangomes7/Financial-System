package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.sale.dto.CreateSaleItemRequest;
import br.com.financial.sale.dto.CreateSaleRequest;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteCompanyIdentificationPdfIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldApplyCnpjPriorityAndOptionalCtfConsistentlyAcrossAllPdfHeadersAndCompanyProfileUpdates()
      throws Exception {
    // 1. Initialize Company A with BOTH CNPJ and CPF plus optional CTF
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "11.222.333/0001-81",
                                "529.982.247-25",
                                "1234567-8",
                                "Criadouro Alpha Ltda",
                                "alpha@criadouro.test",
                                "+5511999990000",
                                null,
                                "alpha@criadouro.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    String tokenA =
        objectMapper
            .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
            .accessToken();

    mockMvc
        .perform(
            get("/api/company/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cnpj").value("11222333000181"))
        .andExpect(jsonPath("$.cpf").value("52998224725"))
        .andExpect(jsonPath("$.ctfNumber").value("1234567-8"));

    CustomerResponse customerA = createCustomer(tokenA, "98765432100", "Joao Silva");
    ProductResponse birdA = createProduct(tokenA, "Arara Azul", 10, new BigDecimal("2500.00"));

    MvcResult saleRes =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerA.id(),
                                null,
                                BigDecimal.ZERO,
                                "Venda Alpha",
                                List.of(new CreateSaleItemRequest(birdA.id(), 1)),
                                1,
                                LocalDate.of(2027, 2, 10),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    SaleResponse saleA =
        objectMapper.readValue(saleRes.getResponse().getContentAsString(), SaleResponse.class);

    MvcResult reservationRes =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customerA.id(),
                                List.of(new CreateReservationItemRequest(birdA.id(), 1)),
                                Instant.parse("2026-07-01T12:00:00Z"),
                                LocalDate.of(2026, 9, 1),
                                new BigDecimal("2500.00"),
                                "Reserva Alpha",
                                null,
                                null,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    ReservationResponse resA =
        objectMapper.readValue(
            reservationRes.getResponse().getContentAsString(), ReservationResponse.class);

    // Verify CNPJ + CTF displayed and company CPF (529.982.247-25) NOT displayed across all 3 PDFs
    byte[] singleSalePdfA =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(singleSalePdfA))
        .contains("CNPJ: 11.222.333/0001-81")
        .contains("CTF: 1234567-8")
        .doesNotContain("529.982.247-25");

    byte[] summarySalePdfA =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(summarySalePdfA))
        .contains("CNPJ: 11.222.333/0001-81")
        .contains("CTF: 1234567-8")
        .doesNotContain("529.982.247-25");

    byte[] reservationPdfA =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", resA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(reservationPdfA))
        .contains("CNPJ: 11.222.333/0001-81")
        .contains("CTF: 1234567-8")
        .doesNotContain("529.982.247-25");

    // 2. Reject invalid CTF via PUT /api/company/me
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            "11222333000181",
                            null,
                            "BAD-CTF",
                            "Criadouro Alpha Ltda",
                            "alpha@criadouro.test",
                            "+5511999990000",
                            null))))
        .andExpect(status().isBadRequest());

    // 3. Update Company A to CPF-only and remove CTF -> PDFs switch to CPF cleanly and omit CTF
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            null,
                            "529.982.247-25",
                            null,
                            "Criadouro Alpha PF",
                            "alpha@criadouro.test",
                            "+5511999990000",
                            null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cnpj").isEmpty())
        .andExpect(jsonPath("$.cpf").value("52998224725"))
        .andExpect(jsonPath("$.ctfNumber").isEmpty());

    byte[] updatedSalePdfA =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(updatedSalePdfA))
        .contains("Criadouro Alpha PF")
        .contains("CPF: 529.982.247-25")
        .doesNotContain("CNPJ:")
        .doesNotContain("CTF:");

    // 4. Multi-tenant isolation: Company B with different CNPJ and no CTF keeps its own header
    String tokenB = seedSecondCompanyAndLogin();
    byte[] summaryPdfB =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(summaryPdfB))
        .contains("Criadouro Beta Ltda")
        .contains("CNPJ: 45.997.418/0001-53")
        .doesNotContain("529.982.247-25")
        .doesNotContain("1234567-8")
        .doesNotContain("CTF:");
  }

  private String seedSecondCompanyAndLogin() throws Exception {
    Company companyB = new Company();
    companyB.setTaxIdentifier("45997418000153");
    companyB.setCnpj("45997418000153");
    companyB.setName("Criadouro Beta Ltda");
    companyB.setEmail("beta@criadouro.test");
    companyB.setStatus(CompanyStatus.ACTIVE);
    companyB = companyRepository.save(companyB);

    CompanyAccount accountB = new CompanyAccount();
    accountB.setCompany(companyB);
    accountB.setEmail("beta@criadouro.test");
    accountB.setPasswordHash(passwordEncoder.encode("StrongPass123!"));
    accountB.setEnabled(true);
    companyAccountRepository.save(accountB);

    MvcResult loginResult =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new LoginRequest("beta@criadouro.test", "StrongPass123!"))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper
        .readValue(loginResult.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
  }

  private CustomerResponse createCustomer(String token, String cpf, String name) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(cpf, name, null, "+5511988887777", null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }

  private ProductResponse createProduct(String token, String name, int qty, BigDecimal price)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/products")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(new CreateProductRequest(name, qty, price))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ProductResponse.class);
  }

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        sb.append(extractor.getTextFromPage(p)).append('\n');
      }
      return sb.toString();
    }
  }
}
