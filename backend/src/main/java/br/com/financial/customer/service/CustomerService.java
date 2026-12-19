package br.com.financial.customer.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.validation.TaxIdentifierValidator;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.dto.UpdateCustomerRequest;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.entity.CustomerType;
import br.com.financial.customer.mapper.CustomerMapper;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.storage.FileStorageService;
import br.com.financial.storage.FileValidationService;
import br.com.financial.storage.FileValidationService.ValidatedUpload;
import br.com.financial.storage.StorageCategory;
import br.com.financial.storage.StoredFile;
import br.com.financial.storage.TransactionalStorageCleaner;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

  private static final String DELETION_PROTECTED_MESSAGE =
      "This record cannot be permanently deleted because it has associated sales, reservations, or historical transactions. You can deactivate it instead.";

  private final CustomerRepository customerRepository;
  private final SaleRepository saleRepository;
  private final ReservationRepository reservationRepository;
  private final CustomerMapper customerMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final FileStorageService fileStorageService;
  private final FileValidationService fileValidationService;
  private final TransactionalStorageCleaner transactionalStorageCleaner;

  public record CustomerPhotoDownload(Resource resource, String contentType) {}

  @Transactional
  public CustomerResponse createCustomer(CreateCustomerRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ResolvedDocument doc =
        resolveAndValidateDocument(request.customerType(), request.documentNumber(), request.cpf());

    if (customerRepository.existsByCompanyIdAndDocumentNumber(companyId, doc.number())) {
      throw new ConflictException(
          doc.type() == CustomerType.COMPANY
              ? "A customer with this CNPJ is already registered."
              : "A customer with this CPF is already registered.");
    }

    Customer customer = new Customer();
    customer.setCompanyId(companyId);
    customer.setCustomerType(doc.type());
    customer.setDocumentNumber(doc.number());
    customer.setCpf(doc.number());
    customer.setName(request.name().trim());
    customer.setPhoto(trimToNull(request.photo()));
    customer.setWhatsapp(trimToNull(request.whatsapp()));
    customer.setAddress(customerMapper.toAddress(request.address()));

    customer = customerRepository.save(customer);
    return customerMapper.toResponse(customer);
  }

  @Transactional(readOnly = true)
  public List<CustomerResponse> listCustomers(String search) {
    return listCustomers(search, false);
  }

  @Transactional(readOnly = true)
  public List<CustomerResponse> listCustomers(String search, boolean includeInactive) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Customer> customers;
    if (StringUtils.hasText(search)) {
      String trimmed = search.trim();
      String digits = TaxIdentifierValidator.normalize(trimmed);
      customers =
          includeInactive
              ? customerRepository.searchAllByCompanyId(companyId, trimmed, digits)
              : customerRepository.searchActiveByCompanyId(companyId, trimmed, digits);
    } else {
      customers =
          includeInactive
              ? customerRepository.findAllByCompanyIdOrderByCreatedAtDesc(companyId)
              : customerRepository.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                  companyId);
    }
    Set<UUID> customersWithHistory = findCustomerIdsWithHistory(companyId);
    return customers.stream()
        .map(c -> customerMapper.toResponse(c, customersWithHistory.contains(c.getId())))
        .toList();
  }

  @Transactional(readOnly = true)
  public CustomerResponse getCustomer(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    return customerMapper.toResponse(customer, hasHistoricalRecords(companyId, id));
  }

  @Transactional
  public CustomerResponse updateCustomer(UUID id, UpdateCustomerRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer = findActiveCustomer(id, companyId);
    ResolvedDocument doc =
        resolveAndValidateDocument(request.customerType(), request.documentNumber(), request.cpf());

    if (customerRepository.existsByCompanyIdAndDocumentNumberAndIdNot(
        companyId, doc.number(), id)) {
      throw new ConflictException(
          doc.type() == CustomerType.COMPANY
              ? "A customer with this CNPJ is already registered."
              : "A customer with this CPF is already registered.");
    }

    customer.setCustomerType(doc.type());
    customer.setDocumentNumber(doc.number());
    customer.setCpf(doc.number());
    customer.setName(request.name().trim());
    if (!StringUtils.hasText(customer.getPhotoStorageKey())) {
      customer.setPhoto(trimToNull(request.photo()));
    }
    customer.setWhatsapp(trimToNull(request.whatsapp()));
    customer.setAddress(customerMapper.toAddress(request.address()));

    customer = customerRepository.save(customer);
    return customerMapper.toResponse(customer, hasHistoricalRecords(companyId, id));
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
    if (hasHistoricalRecords(companyId, id)) {
      throw new ConflictException(DELETION_PROTECTED_MESSAGE);
    }
    customer.setDeletedAt(Instant.now());
    customerRepository.save(customer);
  }

  @Transactional
  public CustomerResponse deactivateCustomer(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    if (customer.getDeletedAt() == null) {
      customer.setDeletedAt(Instant.now());
      customer = customerRepository.save(customer);
    }
    return customerMapper.toResponse(customer, hasHistoricalRecords(companyId, id));
  }

  private boolean hasHistoricalRecords(UUID companyId, UUID customerId) {
    return saleRepository.existsByCompanyIdAndCustomerId(companyId, customerId)
        || reservationRepository.existsByCompanyIdAndCustomerId(companyId, customerId);
  }

  private Set<UUID> findCustomerIdsWithHistory(UUID companyId) {
    Set<UUID> ids = new HashSet<>();
    ids.addAll(saleRepository.findDistinctCustomerIdsByCompanyId(companyId));
    ids.addAll(reservationRepository.findDistinctCustomerIdsByCompanyId(companyId));
    return ids;
  }

  private Customer findActiveCustomer(UUID id, UUID companyId) {
    return customerRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
  }

  private record ResolvedDocument(CustomerType type, String number) {}

  private static ResolvedDocument resolveAndValidateDocument(
      CustomerType requestedType, String documentNumber, String legacyCpf) {
    String raw = StringUtils.hasText(documentNumber) ? documentNumber : legacyCpf;
    String digits = TaxIdentifierValidator.normalize(raw);
    if (!StringUtils.hasText(digits)) {
      throw new BadRequestException(
          requestedType == CustomerType.COMPANY ? "CNPJ is required" : "CPF is required");
    }

    CustomerType resolvedType =
        requestedType != null
            ? requestedType
            : (digits.length() == 14 ? CustomerType.COMPANY : CustomerType.INDIVIDUAL);

    if (resolvedType == CustomerType.COMPANY) {
      if (!TaxIdentifierValidator.isValidCnpjOnly(digits)) {
        throw new BadRequestException("Invalid CNPJ");
      }
    } else {
      if (!TaxIdentifierValidator.isValidCpfOnly(digits)) {
        throw new BadRequestException("Invalid CPF");
      }
    }
    return new ResolvedDocument(resolvedType, digits);
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
