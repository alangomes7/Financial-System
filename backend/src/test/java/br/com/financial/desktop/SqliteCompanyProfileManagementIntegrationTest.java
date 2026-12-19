package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CompanyAddressDto;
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
import br.com.financial.settings.dto.UpdateCompanyBrandingRequest;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import br.com.financial.support.TestFileFixtures;
import com.lowagie.text.pdf.PRStream;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfObject;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

class SqliteCompanyProfileManagementIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldSupportSelfServiceProfileUpdateValidationIsolationAndBrandedPdfPropagation()
      throws Exception {
    seedSystemAdmin("admin@platform.test", "AdminPass123!", true);
    AuthTokenResponse adminAuth =
        login("/api/admin/auth/login", "admin@platform.test", "AdminPass123!");

    // 1. Initialize Company A
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Alpha Inicial",
                                "alpha@inicial.test",
                                "+5511999990000",
                                null,
                                "alpha@login.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    AuthTokenResponse companyAAuth =
        objectMapper.readValue(
            initResult.getResponse().getContentAsString(), AuthTokenResponse.class);
    String tokenA = companyAAuth.accessToken();
    UUID companyAId = companyAAuth.companyId();

    // 2. Seed Company B
    Company companyB = seedSecondCompany();
    String tokenB = login("/api/auth/login", "beta@login.test", "StrongPass123!").accessToken();

    // 3. GET /api/company/me returns registered info for Company A
    mockMvc
        .perform(get("/api/company/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyAId.toString()))
        .andExpect(jsonPath("$.name").value("Empresa Alpha Inicial"))
        .andExpect(jsonPath("$.cnpj").value("11222333000181"))
        .andExpect(jsonPath("$.email").value("alpha@inicial.test"))
        .andExpect(jsonPath("$.phone").value("+5511999990000"));

    // 4. Validation rejects invalid fields with fieldErrors
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            "11.222.333/0001-00",
                            "52998224724",
                            "BAD",
                            "   ",
                            "not-an-email",
                            "12345",
                            new CompanyAddressDto(
                                "123", "Rua A", "10", null, "Centro", "SP", "SAO")))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors").isArray())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='name')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='email')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='cnpj')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='cpf')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='ctfNumber')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='phone')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='address.postalCode')]").isNotEmpty())
        .andExpect(jsonPath("$.fieldErrors[?(@.field=='address.state')]").isNotEmpty());

    // 5. Missing both CNPJ and CPF -> 400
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
                            null,
                            null,
                            "Sem Documento Ltda",
                            "alpha@atualizada.test",
                            null,
                            null))))
        .andExpect(status().isBadRequest());

    // 6. Duplicate tax identifier belonging to Company B -> 409 Conflict
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            companyB.getCnpj(),
                            null,
                            null,
                            "Conflito CNPJ",
                            "alpha@atualizada.test",
                            null,
                            null))))
        .andExpect(status().isConflict());

    // 7. Full profile update (including optional CTF, WhatsApp, and full business address)
    //    with spoofed X-Company-Id and companyId query param attempting to target Company B
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .header("X-Company-Id", companyB.getId().toString())
                .param("companyId", companyB.getId().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            "11.222.333/0001-81",
                            "529.982.247-25",
                            "7654321-0",
                            "Criadouro Alpha Renomeado",
                            "contato@alpha-renomeado.test",
                            "+55 (11) 98765-4321",
                            new CompanyAddressDto(
                                "01310-100",
                                "Av. Paulista",
                                "1000",
                                "Conj. 42",
                                "Bela Vista",
                                "São Paulo",
                                "sp")))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(companyAId.toString()))
        .andExpect(jsonPath("$.name").value("Criadouro Alpha Renomeado"))
        .andExpect(jsonPath("$.cnpj").value("11222333000181"))
        .andExpect(jsonPath("$.cpf").value("52998224725"))
        .andExpect(jsonPath("$.ctfNumber").value("7654321-0"))
        .andExpect(jsonPath("$.email").value("contato@alpha-renomeado.test"))
        .andExpect(jsonPath("$.phone").value("+55 (11) 98765-4321"))
        .andExpect(jsonPath("$.address.postalCode").value("01310100"))
        .andExpect(jsonPath("$.address.street").value("Av. Paulista"))
        .andExpect(jsonPath("$.address.number").value("1000"))
        .andExpect(jsonPath("$.address.complement").value("Conj. 42"))
        .andExpect(jsonPath("$.address.neighborhood").value("Bela Vista"))
        .andExpect(jsonPath("$.address.city").value("São Paulo"))
        .andExpect(jsonPath("$.address.state").value("SP"));

    // Verify Company B was completely untouched
    Company reloadedB = companyRepository.findById(companyB.getId()).orElseThrow();
    assertThat(reloadedB.getName()).isEqualTo("Empresa Beta Ltda");
    assertThat(reloadedB.getEmail()).isEqualTo("beta@empresa.test");
    assertThat(reloadedB.getCtfNumber()).isNull();

    // 8. Authorization: Company A cannot access admin endpoints or Company B
    mockMvc
        .perform(
            get("/api/admin/companies").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/admin/companies/{id}", companyB.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            put("/api/admin/companies/{id}", companyB.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null,
                            companyB.getCnpj(),
                            null,
                            null,
                            "Hacked Beta",
                            "hacked@beta.test",
                            null,
                            null))))
        .andExpect(status().isForbidden());

    // System Admin cannot call tenant-scoped /api/company/me* endpoints
    mockMvc
        .perform(
            get("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken()))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            put("/api/company/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyRequest(
                            null, "11222333000181", null, null, "X", "x@test.com", null, null))))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            put("/api/company/me/branding")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyBrandingRequest("#065F46", "#047857", "#10B981"))))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            multipart("/api/company/me/logo")
                .file(
                    new MockMultipartFile(
                        "file",
                        "logo.png",
                        "image/png",
                        TestFileFixtures.transparentPngBytes(80, 40)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken()))
        .andExpect(status().isForbidden());

    // System Admin retains full /api/admin/companies management permissions
    mockMvc
        .perform(
            get("/api/admin/companies/{id}", companyB.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Empresa Beta Ltda"));

    // 9. Logo validation, upload, replacement, exact PNG transparency preservation & isolation
    mockMvc
        .perform(
            multipart("/api/company/me/logo")
                .file(
                    new MockMultipartFile(
                        "file", "opaque.png", "image/png", TestFileFixtures.opaquePngBytes(120, 60)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            multipart("/api/company/me/logo")
                .file(
                    new MockMultipartFile(
                        "file", "logo.jpg", "image/jpeg", TestFileFixtures.jpegBytes(512)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isBadRequest());

    byte[] firstLogo = TestFileFixtures.transparentPngBytes(120, 50);
    mockMvc
        .perform(
            multipart("/api/company/me/logo")
                .file(new MockMultipartFile("file", "first.png", "image/png", firstLogo))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .header("X-Company-Id", companyB.getId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(true));

    byte[] replacementLogo = TestFileFixtures.transparentPngBytes(180, 60);
    mockMvc
        .perform(
            multipart("/api/company/me/logo")
                .file(new MockMultipartFile("file", "second.png", "image/png", replacementLogo))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(true));

    byte[] downloadedLogoA =
        mockMvc
            .perform(
                get("/api/company/me/logo").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(downloadedLogoA).isEqualTo(replacementLogo);

    // Company B still has no logo
    mockMvc
        .perform(get("/api/company/me/logo").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // 10. Brand color validation and update with spoofed X-Company-Id
    mockMvc
        .perform(
            put("/api/company/me/branding")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyBrandingRequest("not-hex", "#047857", "#10B981"))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            put("/api/company/me/branding")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .header("X-Company-Id", companyB.getId().toString())
                .param("companyId", companyB.getId().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyBrandingRequest("#065F46", "#047857", "#10B981"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.brandPrimaryColor").value("#065F46"))
        .andExpect(jsonPath("$.brandSecondaryColor").value("#047857"))
        .andExpect(jsonPath("$.brandAccentColor").value("#10B981"));

    // 11. Verify all 3 generated PDFs reflect updated company profile, branding, and PNG alpha
    CustomerResponse custA = createCustomer(tokenA, "52998224725", "Cliente Alpha");
    ProductResponse prodA = createProduct(tokenA, "Arara Azul", 5, new BigDecimal("2500.00"));
    SaleResponse saleA = createSale(tokenA, custA.id(), prodA.id());
    ReservationResponse resA = createReservation(tokenA, custA.id(), prodA.id());

    for (String pdfUrl :
        List.of(
            "/api/sales/" + saleA.id() + "/summary-pdf",
            "/api/sales/summary-pdf",
            "/api/reservations/" + resA.id() + "/pdf")) {
      byte[] pdfBytes =
          mockMvc
              .perform(get(pdfUrl).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
              .andExpect(status().isOk())
              .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
              .andReturn()
              .getResponse()
              .getContentAsByteArray();

      assertThat(extractPdfText(pdfBytes))
          .contains("Criadouro Alpha Renomeado")
          .contains("CNPJ: 11.222.333/0001-81")
          .contains("CTF: 7654321-0")
          .contains("contato@alpha-renomeado.test")
          .contains("+55 (11) 98765-4321")
          .contains("Av. Paulista, 1000")
          .contains("Bela Vista")
          .contains("São Paulo/SP")
          .contains("01310-100");
      assertThat(hasEmbeddedImageWithTransparency(pdfBytes)).isTrue();
      String contentStream =
          new String(new PdfReader(pdfBytes).getPageContent(1), StandardCharsets.US_ASCII);
      assertThat(contentStream).contains("0.02"); // red channel of #065F46
    }

    // Verify Company B's PDF remains isolated
    byte[] summaryPdfB =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(summaryPdfB))
        .contains("Empresa Beta Ltda")
        .contains("CNPJ: 45.997.418/0001-53")
        .doesNotContain("Criadouro Alpha Renomeado")
        .doesNotContain("7654321-0")
        .doesNotContain("contato@alpha-renomeado.test");
    assertThat(hasEmbeddedImage(summaryPdfB)).isFalse();

    // 12. Optional fields (CTF, phone, address) can be cleared cleanly & logo deleted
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
                            "   ",
                            "Criadouro Alpha Limpo",
                            "limpo@alpha.test",
                            "   ",
                            new CompanyAddressDto("", "", "", "", "", "", "")))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Criadouro Alpha Limpo"))
        .andExpect(jsonPath("$.ctfNumber").isEmpty())
        .andExpect(jsonPath("$.phone").isEmpty())
        .andExpect(jsonPath("$.address").isEmpty());

    mockMvc
        .perform(delete("/api/company/me/logo").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(false));

    byte[] cleanedPdfA =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(cleanedPdfA))
        .contains("Criadouro Alpha Limpo")
        .doesNotContain("CTF:");
    assertThat(hasEmbeddedImage(cleanedPdfA)).isFalse();
  }

  private AuthTokenResponse login(String endpoint, String email, String password) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private Company seedSecondCompany() {
    Company companyB = new Company();
    companyB.setTaxIdentifier("45997418000153");
    companyB.setCnpj("45997418000153");
    companyB.setName("Empresa Beta Ltda");
    companyB.setEmail("beta@empresa.test");
    companyB.setStatus(CompanyStatus.ACTIVE);
    companyB = companyRepository.save(companyB);

    CompanyAccount accountB = new CompanyAccount();
    accountB.setCompany(companyB);
    accountB.setEmail("beta@login.test");
    accountB.setPasswordHash(passwordEncoder.encode("StrongPass123!"));
    accountB.setEnabled(true);
    companyAccountRepository.save(accountB);
    return companyB;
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

  private SaleResponse createSale(String token, UUID customerId, UUID productId) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/sales")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateSaleRequest(
                                customerId,
                                null,
                                BigDecimal.ZERO,
                                null,
                                List.of(new CreateSaleItemRequest(productId, 1)),
                                2,
                                LocalDate.now().plusDays(15),
                                null,
                                true,
                                null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), SaleResponse.class);
  }

  private ReservationResponse createReservation(String token, UUID customerId, UUID productId)
      throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/reservations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateReservationRequest(
                                customerId,
                                List.of(new CreateReservationItemRequest(productId, 1)),
                                Instant.now(),
                                null,
                                new BigDecimal("2500.00"),
                                null,
                                2,
                                LocalDate.now().plusDays(20),
                                20))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), ReservationResponse.class);
  }

  private static boolean hasEmbeddedImage(byte[] pdfBytes) throws Exception {
    try (PdfReader reader = new PdfReader(pdfBytes)) {
      PdfDictionary resources = reader.getPageN(1).getAsDict(PdfName.RESOURCES);
      PdfDictionary xObjects = resources != null ? resources.getAsDict(PdfName.XOBJECT) : null;
      if (xObjects == null) {
        return false;
      }
      for (PdfName key : xObjects.getKeys()) {
        PdfObject obj = PdfReader.getPdfObject(xObjects.get(key));
        if (obj instanceof PRStream stream
            && PdfName.IMAGE.equals(stream.getAsName(PdfName.SUBTYPE))) {
          return true;
        }
      }
      return false;
    }
  }

  private static boolean hasEmbeddedImageWithTransparency(byte[] pdfBytes) throws Exception {
    try (PdfReader reader = new PdfReader(pdfBytes)) {
      PdfDictionary resources = reader.getPageN(1).getAsDict(PdfName.RESOURCES);
      PdfDictionary xObjects = resources != null ? resources.getAsDict(PdfName.XOBJECT) : null;
      if (xObjects == null) {
        return false;
      }
      for (PdfName key : xObjects.getKeys()) {
        PdfObject obj = PdfReader.getPdfObject(xObjects.get(key));
        if (obj instanceof PRStream stream
            && PdfName.IMAGE.equals(stream.getAsName(PdfName.SUBTYPE))
            && (stream.get(PdfName.SMASK) != null || stream.get(PdfName.MASK) != null)) {
          return true;
        }
      }
      return false;
    }
  }

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        sb.append(extractor.getTextFromPage(p)).append('\n');
      }
      return sb.toString().replaceAll("\\s+", " ");
    }
  }
}
