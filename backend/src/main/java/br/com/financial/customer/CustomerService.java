package br.com.financial.customer;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

  private final CustomerRepository customerRepository;
  private final AuditService auditService;

  public CustomerService(CustomerRepository customerRepository, AuditService auditService) {
    this.customerRepository = customerRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public Page<CustomerResponse> getCustomers(
      UUID companyId, String search, Boolean active, Pageable pageable) {
    String normalizedSearch = normalizeOptional(search);
    return customerRepository
        .searchCustomers(companyId, normalizedSearch, active, pageable)
        .map(this::toResponse);
  }

  @Transactional(readOnly = true)
  public CustomerResponse getCustomerById(UUID companyId, UUID id) {
    return customerRepository
        .findByIdAndCompanyId(id, companyId)
        .map(this::toResponse)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));
  }

  @Transactional
  public CustomerResponse createCustomer(UUID companyId, CustomerRequest request, UUID actorId) {
    String normalizedCpf = normalizeCpf(request.cpf());
    if (customerRepository.existsByCompanyIdAndCpf(companyId, normalizedCpf)) {
      throw new BusinessRuleException("Customer CPF already exists.");
    }

    CustomerModel customer = new CustomerModel();
    customer.setCompanyId(companyId);
    applyRequest(customer, request, normalizedCpf);
    customer.setActive(true);

    CustomerModel savedCustomer = customerRepository.save(customer);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CUSTOMER_CREATED,
        "CUSTOMER",
        savedCustomer.getId());
    return toResponse(savedCustomer);
  }

  @Transactional
  public CustomerResponse updateCustomer(
      UUID companyId, UUID id, CustomerRequest request, UUID actorId) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));

    String normalizedCpf = normalizeCpf(request.cpf());
    if (customerRepository.existsByCompanyIdAndCpfAndIdNot(companyId, normalizedCpf, id)) {
      throw new BusinessRuleException("Customer CPF already exists.");
    }

    applyRequest(customer, request, normalizedCpf);

    CustomerModel updatedCustomer = customerRepository.save(customer);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CUSTOMER_UPDATED,
        "CUSTOMER",
        updatedCustomer.getId());
    return toResponse(updatedCustomer);
  }

  @Transactional
  public CustomerResponse deactivateCustomer(UUID companyId, UUID id, UUID actorId) {
    CustomerModel customer =
        customerRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));

    customer.setActive(false);
    CustomerModel savedCustomer = customerRepository.save(customer);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CUSTOMER_DEACTIVATED,
        "CUSTOMER",
        savedCustomer.getId());
    return toResponse(savedCustomer);
  }

  private void applyRequest(CustomerModel customer, CustomerRequest request, String normalizedCpf) {
    customer.setColaborador(request.colaborador().trim());
    customer.setNumeroContato(request.numeroContato().trim());
    customer.setCpf(normalizedCpf);
    customer.setRg(request.rg().trim());
    customer.setEmailGoogleDrive(request.emailGoogleDrive().trim());
    customer.setCep(normalizeCep(request.cep()));
    customer.setRua(request.rua().trim());
    customer.setNumeroEndereco(request.numeroEndereco().trim());
    customer.setComplemento(normalizeOptional(request.complemento()));
    customer.setBairro(request.bairro().trim());
    customer.setCidade(request.cidade().trim());
    customer.setUf(request.uf().trim().toUpperCase(java.util.Locale.ROOT));
    customer.setCtf(normalizeOptional(request.ctf()));
    customer.setCriatorio(request.criatorio());
  }

  private String normalizeCpf(String value) {
    return value.replaceAll("[.\\-]", "").trim();
  }

  private String normalizeCep(String value) {
    String digits = value.replace("-", "").trim();
    return digits.substring(0, 5) + "-" + digits.substring(5);
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private CustomerResponse toResponse(CustomerModel model) {
    return new CustomerResponse(
        model.getId(),
        model.getColaborador(),
        model.getNumeroContato(),
        model.getCpf(),
        model.getRg(),
        model.getEmailGoogleDrive(),
        model.getCep(),
        model.getRua(),
        model.getNumeroEndereco(),
        model.getComplemento(),
        model.getBairro(),
        model.getCidade(),
        model.getUf(),
        model.getCtf(),
        model.getCriatorio(),
        model.isActive(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
