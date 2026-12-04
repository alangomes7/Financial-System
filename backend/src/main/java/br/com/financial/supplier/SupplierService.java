package br.com.financial.supplier;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {

  private final SupplierRepository supplierRepository;
  private final AuditService auditService;

  public SupplierService(SupplierRepository supplierRepository, AuditService auditService) {
    this.supplierRepository = supplierRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public Page<SupplierResponse> getSuppliers(
      UUID companyId, String search, Boolean active, Pageable pageable) {
    return supplierRepository
        .searchSuppliers(companyId, normalizeOptional(search), active, pageable)
        .map(this::toResponse);
  }

  @Transactional(readOnly = true)
  public SupplierResponse getSupplierById(UUID companyId, UUID id) {
    return supplierRepository
        .findByIdAndCompanyId(id, companyId)
        .map(this::toResponse)
        .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with ID: " + id));
  }

  @Transactional
  public SupplierResponse createSupplier(UUID companyId, SupplierRequest request, UUID actorId) {
    String taxDocument = normalizeTaxDocument(request.taxDocument());
    if (taxDocument != null
        && supplierRepository.existsByCompanyIdAndTaxDocument(companyId, taxDocument)) {
      throw new BusinessRuleException("Supplier tax document already exists.");
    }

    SupplierModel supplier = new SupplierModel();
    supplier.setCompanyId(companyId);
    applyRequest(supplier, request, taxDocument);
    supplier.setActive(true);

    SupplierModel savedSupplier = supplierRepository.save(supplier);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.SUPPLIER_CREATED,
        "SUPPLIER",
        savedSupplier.getId());
    return toResponse(savedSupplier);
  }

  @Transactional
  public SupplierResponse updateSupplier(
      UUID companyId, UUID id, SupplierRequest request, UUID actorId) {
    SupplierModel supplier =
        supplierRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with ID: " + id));

    String taxDocument = normalizeTaxDocument(request.taxDocument());
    if (taxDocument != null
        && supplierRepository.existsByCompanyIdAndTaxDocumentAndIdNot(companyId, taxDocument, id)) {
      throw new BusinessRuleException("Supplier tax document already exists.");
    }

    applyRequest(supplier, request, taxDocument);
    SupplierModel updatedSupplier = supplierRepository.save(supplier);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.SUPPLIER_UPDATED,
        "SUPPLIER",
        updatedSupplier.getId());
    return toResponse(updatedSupplier);
  }

  @Transactional
  public SupplierResponse deactivateSupplier(UUID companyId, UUID id, UUID actorId) {
    SupplierModel supplier =
        supplierRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with ID: " + id));

    supplier.setActive(false);
    SupplierModel savedSupplier = supplierRepository.save(supplier);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.SUPPLIER_DEACTIVATED,
        "SUPPLIER",
        savedSupplier.getId());
    return toResponse(savedSupplier);
  }

  private void applyRequest(
      SupplierModel supplier, SupplierRequest request, String normalizedTaxDocument) {
    supplier.setLegalName(request.legalName().trim());
    supplier.setTradeName(normalizeOptional(request.tradeName()));
    supplier.setTaxDocument(normalizedTaxDocument);
    supplier.setContactName(normalizeOptional(request.contactName()));
    supplier.setEmail(normalizeOptional(request.email()));
    supplier.setPhone(normalizeOptional(request.phone()));
    supplier.setCep(normalizeCep(request.cep()));
    supplier.setStreet(normalizeOptional(request.street()));
    supplier.setAddressNumber(normalizeOptional(request.addressNumber()));
    supplier.setComplement(normalizeOptional(request.complement()));
    supplier.setNeighborhood(normalizeOptional(request.neighborhood()));
    supplier.setCity(normalizeOptional(request.city()));
    String state = normalizeOptional(request.state());
    supplier.setState(state == null ? null : state.toUpperCase(Locale.ROOT));
    supplier.setBankName(normalizeOptional(request.bankName()));
    supplier.setBankBranch(normalizeOptional(request.bankBranch()));
    supplier.setBankAccount(normalizeOptional(request.bankAccount()));
    supplier.setPixKey(normalizeOptional(request.pixKey()));
    String preferredPaymentMethod = normalizeOptional(request.preferredPaymentMethod());
    supplier.setPreferredPaymentMethod(
        preferredPaymentMethod == null ? null : preferredPaymentMethod.toUpperCase(Locale.ROOT));
    supplier.setDefaultPaymentTermDays(request.defaultPaymentTermDays());
    supplier.setNotes(normalizeOptional(request.notes()));
  }

  private String normalizeTaxDocument(String value) {
    String normalized = normalizeOptional(value);
    return normalized == null
        ? null
        : normalized.replaceAll("[./\\-\\s]", "").toUpperCase(Locale.ROOT);
  }

  private String normalizeCep(String value) {
    String normalized = normalizeOptional(value);
    if (normalized == null) {
      return null;
    }
    String digits = normalized.replace("-", "");
    return digits.substring(0, 5) + "-" + digits.substring(5);
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private SupplierResponse toResponse(SupplierModel model) {
    return new SupplierResponse(
        model.getId(),
        model.getLegalName(),
        model.getTradeName(),
        model.getTaxDocument(),
        model.getContactName(),
        model.getEmail(),
        model.getPhone(),
        model.getCep(),
        model.getStreet(),
        model.getAddressNumber(),
        model.getComplement(),
        model.getNeighborhood(),
        model.getCity(),
        model.getState(),
        model.getBankName(),
        model.getBankBranch(),
        model.getBankAccount(),
        model.getPixKey(),
        model.getPreferredPaymentMethod(),
        model.getDefaultPaymentTermDays(),
        model.getNotes(),
        model.isActive(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
