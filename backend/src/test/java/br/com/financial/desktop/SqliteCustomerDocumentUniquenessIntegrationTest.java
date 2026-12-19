package br.com.financial.desktop;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.entity.CustomerType;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteCustomerDocumentUniquenessIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldValidateAndEnforceCpfAndCnpjUniquenessForCustomers() throws Exception {
    String token = initializeCompanyAndLogin();

    // 1. Create INDIVIDUAL with formatted CPF -> stored normalized
    MvcResult indRes =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                null,
                                CustomerType.INDIVIDUAL,
                                "529.982.247-25",
                                "Pessoa Fisica",
                                null,
                                "+5511988887777",
                                null))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.customerType").value("INDIVIDUAL"))
            .andExpect(jsonPath("$.documentNumber").value("52998224725"))
            .andExpect(jsonPath("$.cpf").value("52998224725"))
            .andReturn();
    CustomerResponse individual =
        objectMapper.readValue(indRes.getResponse().getContentAsString(), CustomerResponse.class);

    // 2. Create COMPANY with formatted CNPJ -> stored normalized
    MvcResult compRes =
        mockMvc
            .perform(
                post("/api/customers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new CreateCustomerRequest(
                                null,
                                CustomerType.COMPANY,
                                "11.222.333/0001-81",
                                "Empresa Cliente LTDA",
                                null,
                                "+5511977776666",
                                null))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.customerType").value("COMPANY"))
            .andExpect(jsonPath("$.documentNumber").value("11222333000181"))
            .andExpect(jsonPath("$.cpf").value("11222333000181"))
            .andReturn();
    CustomerResponse company =
        objectMapper.readValue(compRes.getResponse().getContentAsString(), CustomerResponse.class);

    // 3. Duplicate CPF (different formatting) -> 409 Conflict
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            null,
                            CustomerType.INDIVIDUAL,
                            " 52998224725 ",
                            "Duplicada PF",
                            null,
                            null,
                            null))))
        .andExpect(status().isConflict());

    // 4. Duplicate CNPJ (different formatting) -> 409 Conflict
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            null,
                            CustomerType.COMPANY,
                            "11222333000181",
                            "Duplicada PJ",
                            null,
                            null,
                            null))))
        .andExpect(status().isConflict());

    // 5. Updating company to individual's CPF -> 409 Conflict
    mockMvc
        .perform(
            put("/api/customers/" + company.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCustomerRequest(
                            null,
                            CustomerType.INDIVIDUAL,
                            "529.982.247-25",
                            "Empresa Cliente LTDA",
                            null,
                            "+5511977776666",
                            null))))
        .andExpect(status().isConflict());

    // 6. Updating customer keeping its own document -> 200 OK
    mockMvc
        .perform(
            put("/api/customers/" + individual.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new UpdateCustomerRequest(
                            null,
                            CustomerType.INDIVIDUAL,
                            "529.982.247-25",
                            "Pessoa Fisica Atualizada",
                            null,
                            "+5511988887777",
                            null))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Pessoa Fisica Atualizada"));

    // 7. Invalid CPF check digit -> 400 Bad Request
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            null,
                            CustomerType.INDIVIDUAL,
                            "529.982.247-00",
                            "CPF Invalido",
                            null,
                            null,
                            null))))
        .andExpect(status().isBadRequest());

    // 8. Invalid CNPJ check digit -> 400 Bad Request
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            null,
                            CustomerType.COMPANY,
                            "11.222.333/0001-00",
                            "CNPJ Invalido",
                            null,
                            null,
                            null))))
        .andExpect(status().isBadRequest());

    // 9. Type/document mismatch (CPF for COMPANY) -> 400 Bad Request
    mockMvc
        .perform(
            post("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        new CreateCustomerRequest(
                            null,
                            CustomerType.COMPANY,
                            "111.444.777-35",
                            "Tipo Incompativel",
                            null,
                            null,
                            null))))
        .andExpect(status().isBadRequest());
  }

  private String initializeCompanyAndLogin() throws Exception {
    MvcResult initResult =
        mockMvc
            .perform(
                post("/api/desktop/setup/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            new DesktopFirstRunSetupRequest(
                                "11222333000181",
                                "Empresa Doc Unico",
                                "doc@empresa.test",
                                "+5511999990000",
                                null,
                                "doc@login.test",
                                "StrongPass123!",
                                "America/Sao_Paulo"))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
        .accessToken();
  }
}
