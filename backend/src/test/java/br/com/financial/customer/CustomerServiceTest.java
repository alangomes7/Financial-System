package br.com.financial.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class CustomerServiceTest {

  private final CustomerRepository customerRepository = mock(CustomerRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final CustomerService customerService =
      new CustomerService(customerRepository, auditService);
  private final UUID companyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();

  @Test
  void createsCustomerAndNormalizesOptionalAndBrazilianFields() {
    UUID id = UUID.randomUUID();
    when(customerRepository.existsByCompanyIdAndCpf(companyId, "52998224725")).thenReturn(false);
    when(customerRepository.save(any(CustomerModel.class)))
        .thenAnswer(
            invocation -> {
              CustomerModel model = invocation.getArgument(0);
              model.setId(id);
              return model;
            });

    CustomerRequest request =
        request(
            "  Maria Silva  ",
            " (11) 99999-8888 ",
            "529.982.247-25",
            "12.345.678-9",
            " maria@gmail.com ",
            "12345678",
            " Rua A ",
            " 100 ",
            " ",
            " Centro ",
            " São Paulo ",
            "sp",
            " ",
            null);

    CustomerResponse response = customerService.createCustomer(companyId, request, actorId);

    assertThat(response.id()).isEqualTo(id);
    assertThat(response.colaborador()).isEqualTo("Maria Silva");
    assertThat(response.numeroContato()).isEqualTo("(11) 99999-8888");
    assertThat(response.cpf()).isEqualTo("52998224725");
    assertThat(response.rg()).isEqualTo("12.345.678-9");
    assertThat(response.emailGoogleDrive()).isEqualTo("maria@gmail.com");
    assertThat(response.cep()).isEqualTo("12345-678");
    assertThat(response.rua()).isEqualTo("Rua A");
    assertThat(response.numeroEndereco()).isEqualTo("100");
    assertThat(response.complemento()).isNull();
    assertThat(response.bairro()).isEqualTo("Centro");
    assertThat(response.cidade()).isEqualTo("São Paulo");
    assertThat(response.uf()).isEqualTo("SP");
    assertThat(response.ctf()).isNull();
    assertThat(response.criatorio()).isNull();
    assertThat(response.active()).isTrue();
    verify(auditService)
        .record(
            companyId, actorId, AccountType.COMPANY, AuditAction.CUSTOMER_CREATED, "CUSTOMER", id);
  }

  @Test
  void rejectsDuplicateCpfOnCreate() {
    when(customerRepository.existsByCompanyIdAndCpf(companyId, "52998224725")).thenReturn(true);

    assertThatThrownBy(() -> customerService.createCustomer(companyId, request(), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Customer CPF already exists.");
    verifyNoInteractions(auditService);
  }

  @Test
  void updatesCustomerAndRecordsAuditEvent() {
    UUID id = UUID.randomUUID();
    CustomerModel existing = customer(id, "Old Name", "11144477735", true);
    when(customerRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(customerRepository.existsByCompanyIdAndCpfAndIdNot(companyId, "52998224725", id))
        .thenReturn(false);
    when(customerRepository.save(existing)).thenReturn(existing);

    CustomerRequest request =
        request(
            "New Name",
            "11999999999",
            "52998224725",
            "MG-1234567",
            "new@gmail.com",
            "01001000",
            "Av Paulista",
            "500",
            "Sala 12",
            "Bela Vista",
            "São Paulo",
            "SP",
            "CTF-123",
            UUID.fromString("c1c430b5-5257-4e84-a69a-605608a5369f"));

    CustomerResponse response = customerService.updateCustomer(companyId, id, request, actorId);

    assertThat(response.colaborador()).isEqualTo("New Name");
    assertThat(response.cpf()).isEqualTo("52998224725");
    assertThat(response.emailGoogleDrive()).isEqualTo("new@gmail.com");
    assertThat(response.cep()).isEqualTo("01001-000");
    assertThat(response.complemento()).isEqualTo("Sala 12");
    assertThat(response.ctf()).isEqualTo("CTF-123");
    assertThat(response.criatorio()).isEqualTo(request.criatorio());
    verify(auditService)
        .record(
            companyId, actorId, AccountType.COMPANY, AuditAction.CUSTOMER_UPDATED, "CUSTOMER", id);
  }

  @Test
  void rejectsDuplicateCpfOnUpdate() {
    UUID id = UUID.randomUUID();
    CustomerModel existing = customer(id, "Old Name", "11144477735", true);
    when(customerRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(customerRepository.existsByCompanyIdAndCpfAndIdNot(companyId, "52998224725", id))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                customerService.updateCustomer(
                    companyId, id, request("New Name", "52998224725"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Customer CPF already exists.");
    verifyNoInteractions(auditService);
  }

  @Test
  void deactivatesCustomerAndRecordsAuditEvent() {
    UUID id = UUID.randomUUID();
    CustomerModel existing = customer(id, "Customer", "52998224725", true);
    when(customerRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(customerRepository.save(existing)).thenReturn(existing);

    CustomerResponse response = customerService.deactivateCustomer(companyId, id, actorId);

    assertThat(response.active()).isFalse();
    verify(customerRepository).save(existing);
    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.CUSTOMER_DEACTIVATED,
            "CUSTOMER",
            id);
  }

  @Test
  void throwsNotFoundWhenGettingNonExistentOrOtherCompanyCustomer() {
    UUID id = UUID.randomUUID();
    when(customerRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> customerService.getCustomerById(companyId, id))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Customer not found with ID: " + id);
  }

  @Test
  void searchesCustomersScopedByCompanyWithTrimmedSearchAndActiveFilter() {
    var pageable = PageRequest.of(0, 20);
    when(customerRepository.searchCustomers(eq(companyId), eq("maria"), eq(true), eq(pageable)))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    var page = customerService.getCustomers(companyId, "  maria  ", true, pageable);

    assertThat(page.getTotalElements()).isZero();
    verify(customerRepository).searchCustomers(companyId, "maria", true, pageable);
  }

  @Test
  void validatesBrazilianCpfCheckDigits() {
    CpfValidator validator = new CpfValidator();

    assertThat(validator.isValid("529.982.247-25", null)).isTrue();
    assertThat(validator.isValid("123.456.789-00", null)).isFalse();
    assertThat(validator.isValid("111.111.111-11", null)).isFalse();
  }

  private CustomerRequest request() {
    return request("Maria Silva", "52998224725");
  }

  private CustomerRequest request(String colaborador, String cpf) {
    return request(
        colaborador,
        "11999998888",
        cpf,
        "123456789",
        "maria@example.com",
        "12345678",
        "Rua A",
        "100",
        null,
        "Centro",
        "São Paulo",
        "SP",
        null,
        null);
  }

  private CustomerRequest request(
      String colaborador,
      String numeroContato,
      String cpf,
      String rg,
      String emailGoogleDrive,
      String cep,
      String rua,
      String numeroEndereco,
      String complemento,
      String bairro,
      String cidade,
      String uf,
      String ctf,
      UUID criatorio) {
    return new CustomerRequest(
        colaborador,
        numeroContato,
        cpf,
        rg,
        emailGoogleDrive,
        cep,
        rua,
        numeroEndereco,
        complemento,
        bairro,
        cidade,
        uf,
        ctf,
        criatorio);
  }

  private CustomerModel customer(UUID id, String colaborador, String cpf, boolean active) {
    CustomerModel model = new CustomerModel();
    model.setId(id);
    model.setCompanyId(companyId);
    model.setColaborador(colaborador);
    model.setNumeroContato("11999998888");
    model.setCpf(cpf);
    model.setRg("123456789");
    model.setEmailGoogleDrive("maria@example.com");
    model.setCep("12345-678");
    model.setRua("Rua A");
    model.setNumeroEndereco("100");
    model.setBairro("Centro");
    model.setCidade("São Paulo");
    model.setUf("SP");
    model.setActive(active);
    model.setCreatedAt(LocalDateTime.now());
    model.setUpdatedAt(LocalDateTime.now());
    return model;
  }
}
