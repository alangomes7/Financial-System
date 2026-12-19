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

class SqliteCompanyBrandingPdfIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldIsolateCompanyBrandingAndRenderLogosAndPalettesInAllGeneratedPdfs()
      throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Alpha Ltda",
                                "alpha@empresa.test",
                                "+5511999990000",
                                null,
                                "alpha@empresa.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    String tokenA =
        objectMapper
            .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
            .accessToken();

    // 1. Opaque PNG & non-PNG uploads are rejected
    MockMultipartFile opaqueLogo =
        new MockMultipartFile(
            "file", "opaque.png", "image/png", TestFileFixtures.opaquePngBytes(120, 60));
    mockMvc
        .perform(
            multipart("/api/settings/branding/logo")
                .file(opaqueLogo)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isBadRequest());

    MockMultipartFile jpegLogo =
        new MockMultipartFile(
            "file", "logo.jpg", "image/jpeg", TestFileFixtures.jpegBytes(512));
    mockMvc
        .perform(
            multipart("/api/settings/branding/logo")
                .file(jpegLogo)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isBadRequest());

    // 2. Upload valid transparent PNG logo & save custom brand colors for Company A
    byte[] transparentLogo = TestFileFixtures.transparentPngBytes(160, 60);
    mockMvc
        .perform(
            multipart("/api/settings/branding/logo")
                .file(
                    new MockMultipartFile(
                        "file", "alpha-logo.png", "image/png", transparentLogo))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(true))
        .andExpect(jsonPath("$.logoUrl").value("/api/settings/branding/logo"));

    byte[] downloadedLogo =
        mockMvc
            .perform(
                get("/api/settings/branding/logo")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(downloadedLogo).isEqualTo(transparentLogo);

    mockMvc
        .perform(
            put("/api/settings/branding")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCompanyBrandingRequest("#065F46", "#047857", "#10B981"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.brandPrimaryColor").value("#065F46"))
        .andExpect(jsonPath("$.brandSecondaryColor").value("#047857"))
        .andExpect(jsonPath("$.brandAccentColor").value("#10B981"));

    // 3. Create Sale + Reservation in Company A and verify PDFs include Image XObject & brand color
    CustomerResponse custA = createCustomer(tokenA, "52998224725", "Cliente Alpha");
    ProductResponse prodA =
        createProduct(tokenA, "Arara Azul", 5, new BigDecimal("2500.00"));

    SaleResponse saleA =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateSaleRequest(
                                    custA.id(),
                                    null,
                                    BigDecimal.ZERO,
                                    null,
                                    List.of(new CreateSaleItemRequest(prodA.id(), 1)),
                                    2,
                                    LocalDate.now().plusDays(15),
                                    null,
                                    true,
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    byte[] salePdfA =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(salePdfA)).contains("Empresa Alpha Ltda");
    assertThat(hasEmbeddedImage(salePdfA)).isTrue();
    String saleStreamA = new String(new PdfReader(salePdfA).getPageContent(1), StandardCharsets.US_ASCII);
    assertThat(saleStreamA).contains("0.02"); // red component of #065F46 (~0.0235)

    byte[] summaryPdfA =
        mockMvc
            .perform(
                get("/api/sales/summary-pdf")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(hasEmbeddedImage(summaryPdfA)).isTrue();

    ReservationResponse resA =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateReservationRequest(
                                    custA.id(),
                                    List.of(new CreateReservationItemRequest(prodA.id(), 1)),
                                    Instant.now(),
                                    null,
                                    new BigDecimal("2500.00"),
                                    null,
                                    2,
                                    LocalDate.now().plusDays(20),
                                    20))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            ReservationResponse.class);

    byte[] resPdfA =
        mockMvc
            .perform(
                get("/api/reservations/{id}/pdf", resA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(resPdfA)).contains("Empresa Alpha Ltda");
    assertThat(hasEmbeddedImage(resPdfA)).isTrue();

    // 4. Multi-tenant isolation: Company B has no logo and default/custom different colors
    String tokenB = seedSecondCompanyAndLogin();
    mockMvc
        .perform(get("/api/settings").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(false))
        .andExpect(jsonPath("$.brandPrimaryColor").doesNotExist());

    mockMvc
        .perform(
            get("/api/settings/branding/logo")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    CustomerResponse custB = createCustomer(tokenB, "98765432100", "Cliente Beta");
    ProductResponse prodB = createProduct(tokenB, "Calopsita", 4, new BigDecimal("300.00"));
    SaleResponse saleB =
        objectMapper.readValue(
            mockMvc
                .perform(
                    post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            objectMapper.writeValueAsString(
                                new CreateSaleRequest(
                                    custB.id(),
                                    null,
                                    BigDecimal.ZERO,
                                    null,
                                    List.of(new CreateSaleItemRequest(prodB.id(), 1)),
                                    1,
                                    LocalDate.now().plusDays(10),
                                    null,
                                    true,
                                    null))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            SaleResponse.class);

    byte[] salePdfB =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleB.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(salePdfB))
        .contains("Empresa Beta Ltda")
        .doesNotContain("Empresa Alpha Ltda");
    assertThat(hasEmbeddedImage(salePdfB)).isFalse();

    // 5. Removing Company A's logo restores fallback header without embedded image
    mockMvc
        .perform(
            delete("/api/settings/branding/logo")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hasLogo").value(false));

    byte[] salePdfAAfterDelete =
        mockMvc
            .perform(
                get("/api/sales/{id}/summary-pdf", saleA.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(extractPdfText(salePdfAAfterDelete)).contains("Empresa Alpha Ltda");
    assertThat(hasEmbeddedImage(salePdfAAfterDelete)).isFalse();
  }

  private String seedSecondCompanyAndLogin() throws Exception {
    Company companyB = new Company();
    companyB.setTaxIdentifier("22333444000155");
    companyB.setName("Empresa Beta Ltda");
    companyB.setEmail("beta@empresa.test");
    companyB.setStatus(CompanyStatus.ACTIVE);
    companyB = companyRepository.save(companyB);

    CompanyAccount accountB = new CompanyAccount();
    accountB.setCompany(companyB);
    accountB.setEmail("beta@empresa.test");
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
                            new LoginRequest("beta@empresa.test", "StrongPass123!"))))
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
