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
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.FileValidationService.ValidatedUpload;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StoredFile;
import br.com.financial.storage.TransactionalStorageCleaner;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class CustomerService {

  private final CustomerRepository customerRepository;
  private final CustomerMapper customerMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final FileStorageService fileStorageService;
  private final FileValidationService fileValidationService;
  private final TransactionalStorageCleaner transactionalStorageCleaner;

  public record CustomerPhotoDownload(Resource resource, String contentType) {}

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
    if (!StringUtils.hasText(customer.getPhotoStorageKey())) {
      customer.setPhoto(trimToNull(request.photo()));
    }
    customer.setWhatsapp(trimToNull(request.whatsapp()));
    customer.setAddress(customerMapper.toAddress(request.address()));

    customer = customerRepository.save(customer);
    return customerMapper.toResponse(customer);
  }

  @Transactional
  public CustomerResponse uploadCustomerPhoto(UUID id, MultipartFile file) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    ValidatedUpload validated = fileValidationService.validateCustomerPhoto(file);

    StoredFile stored =
        fileStorageService.store(
            companyId,
            StorageCategory.CUSTOMER_PHOTOS,
            validated.sanitizedFileName(),
            validated.detectedContentType(),
            validated.bytes());
    transactionalStorageCleaner.deleteOnRollback(stored.storageKey());

    String previousKey = customer.getPhotoStorageKey();
    customer.setPhotoStorageKey(stored.storageKey());
    customer.setPhotoContentType(stored.contentType());
    customer.setPhoto("/api/customers/" + customer.getId() + "/photo");
    customer = customerRepository.save(customer);

    if (StringUtils.hasText(previousKey) && !previousKey.equals(stored.storageKey())) {
      transactionalStorageCleaner.deleteAfterCommit(previousKey);
    }

    return customerMapper.toResponse(customer);
  }

  @Transactional
  public CustomerResponse deleteCustomerPhoto(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    String previousKey = customer.getPhotoStorageKey();

    customer.setPhoto(null);
    customer.setPhotoStorageKey(null);
    customer.setPhotoContentType(null);
    customer = customerRepository.save(customer);

    transactionalStorageCleaner.deleteAfterCommit(previousKey);
    return customerMapper.toResponse(customer);
  }

  @Transactional(readOnly = true)
  public CustomerPhotoDownload loadCustomerPhoto(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

    if (!StringUtils.hasText(customer.getPhotoStorageKey())) {
      throw new ResourceNotFoundException("Customer photo not found");
    }

    Resource resource = fileStorageService.loadAsResource(customer.getPhotoStorageKey());
    String contentType =
        StringUtils.hasText(customer.getPhotoContentType())
            ? customer.getPhotoContentType()
            : "image/jpeg";
    return new CustomerPhotoDownload(resource, contentType);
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
