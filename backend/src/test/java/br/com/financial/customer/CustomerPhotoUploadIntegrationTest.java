package br.com.financial.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.entity.Customer;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StorageOrphanCleanupService;
import br.com.financial.storage.StoredFile;
import br.com.financial.support.AbstractIntegrationTest;
import br.com.financial.support.TestFileFixtures;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

class CustomerPhotoUploadIntegrationTest extends AbstractIntegrationTest {

  @Autowired private FileStorageService fileStorageService;
  @Autowired private StorageOrphanCleanupService storageOrphanCleanupService;

  @Test
  void shouldUploadReplaceDeleteValidateIsolateCustomerPhotoAndCleanupOrphans() throws Exception {
    seedSystemAdmin("admin@platform.com", "AdminPass123!", true);
    AuthTokenResponse adminTokens =
        login("/api/admin/auth/login", "admin@platform.com", "AdminPass123!");

    createCompany(
        adminTokens.accessToken(),
        "11222333000181",
        "Company Alpha",
        "alpha@company.com",
        "alpha@login.com");
    createCompany(
        adminTokens.accessToken(),
        "45997418000153",
        "Company Beta",
        "beta@company.com",
        "beta@login.com");

    AuthTokenResponse alphaTokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse betaTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    CustomerResponse maria = createCustomer(alphaTokens.accessToken(), "52998224725", "Maria");

    // No photo yet -> 404
    mockMvc
        .perform(
            get("/api/customers/{id}/photo", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Reject PDF and > 500 KB image -> 400
    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", maria.id())
                .file(
                    new MockMultipartFile(
                        "file", "doc.pdf", "application/pdf", TestFileFixtures.pdfBytes(128)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", maria.id())
                .file(
                    new MockMultipartFile(
                        "file", "huge.jpg", "image/jpeg", TestFileFixtures.jpegBytes(512_001)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isBadRequest());

    // Upload PNG photo
    byte[] pngBytes = TestFileFixtures.pngBytes(512);
    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", maria.id())
                .file(new MockMultipartFile("file", "avatar.png", "image/png", pngBytes))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.photo").value("/api/customers/" + maria.id() + "/photo"));

    Customer afterPng = customerRepository.findById(maria.id()).orElseThrow();
    String firstKey = afterPng.getPhotoStorageKey();
    assertThat(firstKey).isNotBlank();
    assertThat(fileStorageService.exists(firstKey)).isTrue();

    // Fetch uploaded PNG
    MvcResult fetchPng =
        mockMvc
            .perform(
                get("/api/customers/{id}/photo", maria.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
            .andReturn();
    assertThat(fetchPng.getResponse().getContentAsByteArray()).isEqualTo(pngBytes);

    // Updating customer fields via PUT preserves uploaded photo storage key
    mockMvc
        .perform(
            put("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCustomerRequest("52998224725", "Maria Atualizada", null, null, null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.photo").value("/api/customers/" + maria.id() + "/photo"));
    assertThat(customerRepository.findById(maria.id()).orElseThrow().getPhotoStorageKey())
        .isEqualTo(firstKey);

    // Cross-tenant Company B cannot fetch, upload, or delete Company A's photo -> 404
    mockMvc
        .perform(
            get("/api/customers/{id}/photo", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", maria.id())
                .file(
                    new MockMultipartFile(
                        "file", "hack.jpg", "image/jpeg", TestFileFixtures.jpegBytes(256)))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            delete("/api/customers/{id}/photo", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Replace with WEBP photo -> old PNG file deleted from disk
    byte[] webpBytes = TestFileFixtures.webpBytes(300);
    mockMvc
        .perform(
            multipart("/api/customers/{id}/photo", maria.id())
                .file(new MockMultipartFile("file", "new.webp", "image/webp", webpBytes))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk());

    String secondKey = customerRepository.findById(maria.id()).orElseThrow().getPhotoStorageKey();
    assertThat(secondKey).isNotEqualTo(firstKey);
    assertThat(fileStorageService.exists(firstKey)).isFalse();
    assertThat(fileStorageService.exists(secondKey)).isTrue();

    // Orphan cleanup deletes unreferenced files while keeping active photo intact
    StoredFile orphan =
        fileStorageService.store(
            afterPng.getCompanyId(),
            StorageCategory.CUSTOMER_PHOTOS,
            "orphan.jpg",
            "image/jpeg",
            TestFileFixtures.jpegBytes(128));
    assertThat(fileStorageService.exists(orphan.storageKey())).isTrue();

    int deletedOrphans = storageOrphanCleanupService.cleanupOrphanedFiles(Duration.ZERO);
    assertThat(deletedOrphans).isEqualTo(1);
    assertThat(fileStorageService.exists(orphan.storageKey())).isFalse();
    assertThat(fileStorageService.exists(secondKey)).isTrue();

    // Delete photo -> DB cleared and file removed from disk
    mockMvc
        .perform(
            delete("/api/customers/{id}/photo", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.photo").doesNotExist());

    assertThat(fileStorageService.exists(secondKey)).isFalse();
    mockMvc
        .perform(
            get("/api/customers/{id}/photo", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaTokens.accessToken()))
        .andExpect(status().isNotFound());
  }

  private AuthTokenResponse login(String endpoint, String email, String password) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn();
    return objectMapper.readValue(
        result.getResponse().getContentAsString(), AuthTokenResponse.class);
  }

  private void createCompany(
      String adminToken, String taxId, String name, String companyEmail, String accountEmail)
      throws Exception {
    mockMvc
        .perform(
            post("/api/admin/companies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCompanyRequest(
                            taxId, name, companyEmail, null, null, accountEmail, "CompanyPass123!"))))
        .andExpect(status().isCreated());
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
                            new CreateCustomerRequest(cpf, name, null, null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readValue(res.getResponse().getContentAsString(), CustomerResponse.class);
  }
}
