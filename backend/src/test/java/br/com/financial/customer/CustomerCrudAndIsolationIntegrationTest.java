package br.com.financial.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerAddressDto;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.entity.CustomerType;
import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class CustomerCrudAndIsolationIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldPerformCustomerCrudSearchSoftDeleteAndEnforceTenantIsolation() throws Exception {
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

    AuthTokenResponse companyATokens =
        login("/api/auth/login", "alpha@login.com", "CompanyPass123!");
    AuthTokenResponse companyBTokens =
        login("/api/auth/login", "beta@login.com", "CompanyPass123!");

    // System Admin cannot access customer endpoints
    mockMvc
        .perform(
            get("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
        .andExpect(status().isForbidden());

    // Valid CNPJ is accepted as a COMPANY customer (201 Created per V22)
    MvcResult companyCustomerResult =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                null,
                                CustomerType.COMPANY,
                                "11.222.333/0001-81",
                                "Aviario Parceiro LTDA",
                                null,
                                null,
                                null))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.customerType").value("COMPANY"))
            .andExpect(jsonPath("$.documentNumber").value("11222333000181"))
            .andExpect(jsonPath("$.cpf").value("11222333000181"))
            .andReturn();
    CustomerResponse companyCustomer =
        objectMapper.readValue(
            companyCustomerResult.getResponse().getContentAsString(), CustomerResponse.class);

    // Invalid CNPJ check digit and invalid CPF check digit rejected with 400 Bad Request
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            "11222333000182", "Invalid CNPJ Checksum", null, null, null))))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            "52998224726", "Bad CPF", null, null, null))))
        .andExpect(status().isBadRequest());

    // Create customer in Company A with formatted CPF and address
    CustomerAddressDto address =
        new CustomerAddressDto(
            "01310-100", "Av. Paulista", "1000", "Apt 42", "Bela Vista", "Sao Paulo", "sp");
    MvcResult createResult =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                "529.982.247-25",
                                "  Maria Silva  ",
                                "https://cdn.example.com/maria.jpg",
                                "+5511999998888",
                                address))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.cpf").value("52998224725"))
            .andExpect(jsonPath("$.name").value("Maria Silva"))
            .andExpect(jsonPath("$.address.postalCode").value("01310100"))
            .andExpect(jsonPath("$.address.state").value("SP"))
            .andReturn();

    CustomerResponse maria =
        objectMapper.readValue(
            createResult.getResponse().getContentAsString(), CustomerResponse.class);

    // Duplicate CPF in same company -> 409 Conflict
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            "52998224725", "Duplicate Maria", null, null, null))))
        .andExpect(status().isConflict());

    // Same CPF in Company B -> 201 Created (isolated per tenant)
    MvcResult betaCreateResult =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                "52998224725", "Beta Maria", null, null, null))))
            .andExpect(status().isCreated())
            .andReturn();
    CustomerResponse betaMaria =
        objectMapper.readValue(
            betaCreateResult.getResponse().getContentAsString(), CustomerResponse.class);

    // Second customer in Company A for search tests
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            "11144477735", "Joao Souza", null, null, null))))
        .andExpect(status().isCreated());

    // Search by name and by CPF
    mockMvc
        .perform(
            get("/api/customers")
                .param("search", "maria")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(maria.id().toString()));

    mockMvc
        .perform(
            get("/api/customers")
                .param("search", "111.444")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("Joao Souza"));

    // Tenant isolation: Company B cannot read, update, or delete Company A's customer
    mockMvc
        .perform(
            get("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            put("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCustomerRequest(
                            "52998224725", "Hijacked", null, null, null))))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            delete("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isNotFound());

    // Company B listing only sees Beta Maria
    mockMvc
        .perform(
            get("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyBTokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(betaMaria.id().toString()));

    // Update customer in Company A
    mockMvc
        .perform(
            put("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCustomerRequest(
                            "52998224725",
                            "Maria Oliveira",
                            null,
                            "+5511988887777",
                            address))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Maria Oliveira"))
        .andExpect(jsonPath("$.whatsapp").value("+5511988887777"));

    // Soft delete customer in Company A
    mockMvc
        .perform(
            delete("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isNoContent());

    // Default active customer list hides soft-deleted customer unless includeInactive=true
    mockMvc
        .perform(
            get("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    mockMvc
        .perform(
            get("/api/customers")
                .param("includeInactive", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3));

    // Direct GET by ID returns the deactivated record with active=false for historical reference
    mockMvc
        .perform(
            get("/api/customers/{id}", maria.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false))
        .andExpect(jsonPath("$.deletedAt").isNotEmpty());

    // Record remains in database with deleted_at set
    Customer persisted = customerRepository.findById(maria.id()).orElseThrow();
    assertThat(persisted.getDeletedAt()).isNotNull();
    assertThat(companyCustomer.customerType()).isEqualTo(CustomerType.COMPANY);

    // Per V22 uq_customers_company_document_number, re-creating a customer with the same document_number in the same company returns 409 Conflict
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyATokens.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            "52998224725", "Maria Returned", null, null, null))))
        .andExpect(status().isConflict());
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

  private UUID createCompany(
      String adminAccessToken,
      String taxId,
      String name,
      String companyEmail,
      String accountEmail)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/admin/companies")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCompanyRequest(
                                taxId,
                                name,
                                companyEmail,
                                null,
                                null,
                                accountEmail,
                                "CompanyPass123!"))))
            .andExpect(status().isCreated())
            .andReturn();
    return UUID.fromString(
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }
}
