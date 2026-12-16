package br.com.financial.customer.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.validation.TaxIdentifierValidator;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.mapper.CustomerMapper;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.security.TenantAccessGuard;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class CustomerService {

  private final CustomerRepository customerRepository;
  private final CustomerMapper customerMapper;
  private final TenantAccessGuard tenantAccessGuard;

  @Transactional
  public CustomerResponse createCustomer(CreateCustomerRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    String cpf = TaxIdentifierValidator.normalize(request.cpf());

    if (customerRepository.existsByCompanyIdAndCpfAndDeletedAtIsNull(companyId, cpf)) {
      throw new ConflictException("A customer with this CPF already exists for this company");
    }

    Customer customer = new Customer();
    customer.setCompanyId(companyId);
    customer.setCpf(cpf);
    customer.setName(request.name().trim());
    customer.setPhoto(trimToNull(request.photo()));
    customer.setWhatsapp(trimToNull(request.whatsapp()));
    customer.setAddress(customerMapper.toAddress(request.address()));

    customer = customerRepository.save(customer);
    return customerMapper.toResponse(customer);
  }

  @Transactional(readOnly = true)
  public List<CustomerResponse> listCustomers(String search) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Customer> customers;
    if (StringUtils.hasText(search)) {
      String trimmed = search.trim();
      String digits = TaxIdentifierValidator.normalize(trimmed);
      customers = customerRepository.searchActiveByCompanyId(companyId, trimmed, digits);
    } else {
      customers = customerRepository.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId);
    }
    return customers.stream().map(customerMapper::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public CustomerResponse getCustomer(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    return customerMapper.toResponse(customer);
  }

  @Transactional
  public CustomerResponse updateCustomer(UUID id, UpdateCustomerRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    String cpf = TaxIdentifierValidator.normalize(request.cpf());

    if (customerRepository.existsByCompanyIdAndCpfAndIdNotAndDeletedAtIsNull(companyId, cpf, id)) {
      throw new ConflictException("A customer with this CPF already exists for this company");
    }

    customer.setCpf(cpf);
    customer.setName(request.name().trim());
    customer.setPhoto(trimToNull(request.photo()));
    customer.setWhatsapp(trimToNull(request.whatsapp()));
    customer.setAddress(customerMapper.toAddress(request.address()));

    customer = customerRepository.save(customer);
    return customerMapper.toResponse(customer);
  }

  @Transactional
  public void deleteCustomer(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    customer.setDeletedAt(Instant.now());
    customerRepository.save(customer);
  }

  private Customer findActiveCustomer(UUID id, UUID companyId) {
    return customerRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
