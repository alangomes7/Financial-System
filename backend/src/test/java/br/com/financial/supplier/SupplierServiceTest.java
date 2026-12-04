package br.com.financial.supplier;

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

class SupplierServiceTest {

  private final SupplierRepository supplierRepository = mock(SupplierRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final SupplierService supplierService =
      new SupplierService(supplierRepository, auditService);
  private final UUID companyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();

  @Test
  void createsSupplierAndNormalizesOptionalAndBrazilianFields() {
    UUID id = UUID.randomUUID();
    when(supplierRepository.existsByCompanyIdAndTaxDocument(companyId, "11222333000181"))
        .thenReturn(false);
    when(supplierRepository.save(any(SupplierModel.class)))
        .thenAnswer(
            invocation -> {
              SupplierModel model = invocation.getArgument(0);
              model.setId(id);
              return model;
            });

    SupplierRequest request =
        request(
            "  Supplier Ltda.  ",
            "  Loja Exemplo ",
            "11.222.333/0001-81",
            "  Joana Silva ",
            " compras@example.com ",
            " (11) 99999-8888 ",
            "01310100",
            " Av. Paulista ",
            " 1000 ",
            " Sala 2 ",
            " Bela Vista ",
            " São Paulo ",
            "sp",
            "  Banco Exemplo ",
            " 1234 ",
            " 98765-0 ",
            " compras@example.com ",
            "PIX",
            30,
            "  Preferred delivery after 9 AM  ");

    SupplierResponse response = supplierService.createSupplier(companyId, request, actorId);

    assertThat(response.id()).isEqualTo(id);
    assertThat(response.legalName()).isEqualTo("Supplier Ltda.");
    assertThat(response.tradeName()).isEqualTo("Loja Exemplo");
    assertThat(response.taxDocument()).isEqualTo("11222333000181");
    assertThat(response.contactName()).isEqualTo("Joana Silva");
    assertThat(response.email()).isEqualTo("compras@example.com");
    assertThat(response.cep()).isEqualTo("01310-100");
    assertThat(response.addressNumber()).isEqualTo("1000");
    assertThat(response.state()).isEqualTo("SP");
    assertThat(response.bankName()).isEqualTo("Banco Exemplo");
    assertThat(response.bankBranch()).isEqualTo("1234");
    assertThat(response.bankAccount()).isEqualTo("98765-0");
    assertThat(response.pixKey()).isEqualTo("compras@example.com");
    assertThat(response.preferredPaymentMethod()).isEqualTo("PIX");
    assertThat(response.defaultPaymentTermDays()).isEqualTo(30);
    assertThat(response.notes()).isEqualTo("Preferred delivery after 9 AM");
    assertThat(response.active()).isTrue();
    verify(auditService)
        .record(
            companyId, actorId, AccountType.COMPANY, AuditAction.SUPPLIER_CREATED, "SUPPLIER", id);
  }

  @Test
  void acceptsAnOptionalTaxDocumentAndClearsBlankOptionalFields() {
    when(supplierRepository.save(any(SupplierModel.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    SupplierResponse response =
        supplierService.createSupplier(
            companyId, request("  Supplier Ltda.  ", null, "  "), actorId);

    assertThat(response.legalName()).isEqualTo("Supplier Ltda.");
    assertThat(response.taxDocument()).isNull();
    assertThat(response.tradeName()).isNull();
    assertThat(response.state()).isNull();
  }

  @Test
  void rejectsDuplicateTaxDocumentOnCreate() {
    when(supplierRepository.existsByCompanyIdAndTaxDocument(companyId, "11222333000181"))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                supplierService.createSupplier(
                    companyId, request("Supplier Ltda.", null, "11.222.333/0001-81"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Supplier tax document already exists.");
    verifyNoInteractions(auditService);
  }

  @Test
  void updatesSupplierAndAllowsItsExistingTaxDocument() {
    UUID id = UUID.randomUUID();
    SupplierModel existing = supplier(id, "Old Supplier", "11222333000181", true);
    when(supplierRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(supplierRepository.existsByCompanyIdAndTaxDocumentAndIdNot(
            companyId, "11222333000181", id))
        .thenReturn(false);
    when(supplierRepository.save(existing)).thenReturn(existing);

    SupplierResponse response =
        supplierService.updateSupplier(
            companyId,
            id,
            request("Updated Supplier", "New Trade Name", "11.222.333/0001-81"),
            actorId);

    assertThat(response.legalName()).isEqualTo("Updated Supplier");
    assertThat(response.tradeName()).isEqualTo("New Trade Name");
    assertThat(response.taxDocument()).isEqualTo("11222333000181");
    verify(auditService)
        .record(
            companyId, actorId, AccountType.COMPANY, AuditAction.SUPPLIER_UPDATED, "SUPPLIER", id);
  }

  @Test
  void rejectsTaxDocumentUsedByAnotherSupplierOnUpdate() {
    UUID id = UUID.randomUUID();
    SupplierModel existing = supplier(id, "Old Supplier", null, true);
    when(supplierRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(supplierRepository.existsByCompanyIdAndTaxDocumentAndIdNot(
            companyId, "11222333000181", id))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                supplierService.updateSupplier(
                    companyId, id, request("Updated Supplier", null, "11222333000181"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Supplier tax document already exists.");
    verifyNoInteractions(auditService);
  }

  @Test
  void deactivatesSupplierAndRecordsAuditEvent() {
    UUID id = UUID.randomUUID();
    SupplierModel existing = supplier(id, "Supplier", null, true);
    when(supplierRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(supplierRepository.save(existing)).thenReturn(existing);

    SupplierResponse response = supplierService.deactivateSupplier(companyId, id, actorId);

    assertThat(response.active()).isFalse();
    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.SUPPLIER_DEACTIVATED,
            "SUPPLIER",
            id);
  }

  @Test
  void throwsNotFoundWhenGettingNonExistentOrOtherCompanySupplier() {
    UUID id = UUID.randomUUID();
    when(supplierRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> supplierService.getSupplierById(companyId, id))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Supplier not found with ID: " + id);
  }

  @Test
  void searchesSuppliersScopedByCompanyWithTrimmedSearchAndActiveFilter() {
    var pageable = PageRequest.of(0, 20);
    when(supplierRepository.searchSuppliers(eq(companyId), eq("acme"), eq(true), eq(pageable)))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    var page = supplierService.getSuppliers(companyId, "  acme  ", true, pageable);

    assertThat(page.getTotalElements()).isZero();
    verify(supplierRepository).searchSuppliers(companyId, "acme", true, pageable);
  }

  @Test
  void validatesCpfNumericAndAlphanumericCnpjCheckDigits() {
    SupplierTaxDocumentValidator validator = new SupplierTaxDocumentValidator();

    assertThat(validator.isValid("529.982.247-25", null)).isTrue();
    assertThat(validator.isValid("11.222.333/0001-81", null)).isTrue();
    assertThat(validator.isValid("12.ABC.345/01DE-35", null)).isTrue();
    assertThat(validator.isValid("123.456.789-00", null)).isFalse();
    assertThat(validator.isValid("11.222.333/0001-80", null)).isFalse();
    assertThat(validator.isValid("111.111.111-11", null)).isFalse();
    assertThat(validator.isValid("  ", null)).isTrue();
  }

  private SupplierRequest request(String legalName, String tradeName, String taxDocument) {
    return request(
        legalName,
        tradeName,
        taxDocument,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private SupplierRequest request(
      String legalName,
      String tradeName,
      String taxDocument,
      String contactName,
      String email,
      String phone,
      String cep,
      String street,
      String addressNumber,
      String complement,
      String neighborhood,
      String city,
      String state,
      String bankName,
      String bankBranch,
      String bankAccount,
      String pixKey,
      String preferredPaymentMethod,
      Integer defaultPaymentTermDays,
      String notes) {
    return new SupplierRequest(
        legalName,
        tradeName,
        taxDocument,
        contactName,
        email,
        phone,
        cep,
        street,
        addressNumber,
        complement,
        neighborhood,
        city,
        state,
        bankName,
        bankBranch,
        bankAccount,
        pixKey,
        preferredPaymentMethod,
        defaultPaymentTermDays,
        notes);
  }

  private SupplierModel supplier(UUID id, String legalName, String taxDocument, boolean active) {
    SupplierModel model = new SupplierModel();
    model.setId(id);
    model.setCompanyId(companyId);
    model.setLegalName(legalName);
    model.setTaxDocument(taxDocument);
    model.setActive(active);
    model.setCreatedAt(LocalDateTime.now());
    model.setUpdatedAt(LocalDateTime.now());
    return model;
  }
}
