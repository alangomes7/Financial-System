package br.com.financial.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductServiceTest {

  private final ProductRepository productRepository = mock(ProductRepository.class);
  private final InventoryMovementRepository movementRepository =
      mock(InventoryMovementRepository.class);
  private final InvoiceLineItemRepository invoiceLineItemRepository =
      mock(InvoiceLineItemRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final ProductService productService =
      new ProductService(
          productRepository, movementRepository, invoiceLineItemRepository, auditService);
  private final UUID companyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();

  @Test
  void createsProductPreservingDescriptionAndRecordingInitialStock() {
    UUID id = UUID.randomUUID();
    when(productRepository.save(any(ProductModel.class)))
        .thenAnswer(
            invocation -> {
              ProductModel product = invocation.getArgument(0);
              product.setId(id);
              return product;
            });
    when(movementRepository.save(any(InventoryMovementModel.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    ProductResponse response =
        productService.createProduct(
            companyId,
            request(
                ProductKind.PRODUCT,
                " 001 ",
                "  Original invoice description  ",
                "00012345",
                "010",
                "5102",
                "UN",
                "2.5000",
                "15.2500",
                null,
                null,
                "10.0000",
                null,
                null,
                null,
                null),
            actorId);

    assertThat(response.id()).isEqualTo(id);
    assertThat(response.code()).isEqualTo("001");
    assertThat(response.description()).isEqualTo("  Original invoice description  ");
    assertThat(response.ncm()).isEqualTo("00012345");
    assertThat(response.quantity()).isEqualTo("2.5000");
    assertThat(response.unitPrice()).isEqualTo("15.2500");
    verify(movementRepository).save(any(InventoryMovementModel.class));
    verify(auditService)
        .record(
            companyId, actorId, AccountType.COMPANY, AuditAction.PRODUCT_CREATED, "PRODUCT", id);
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            eq(AccountType.COMPANY),
            eq(AuditAction.INVENTORY_MOVEMENT_CREATED),
            eq("INVENTORY_MOVEMENT"),
            nullable(UUID.class));
  }

  @Test
  void createsServiceWithoutInventoryOrProductTaxFields() {
    when(productRepository.save(any(ProductModel.class)))
        .thenAnswer(
            invocation -> {
              ProductModel product = invocation.getArgument(0);
              product.setId(UUID.randomUUID());
              return product;
            });

    ProductResponse response =
        productService.createProduct(
            companyId,
            request(
                ProductKind.SERVICE,
                "SRV-01",
                "Consulting",
                null,
                null,
                null,
                "HOUR",
                null,
                "100.00",
                null,
                null,
                null,
                null,
                null,
                "100.00",
                "5.00"),
            actorId);

    assertThat(response.quantity()).isNull();
    assertThat(response.ncm()).isNull();
    assertThat(response.issqnBase()).isEqualTo("100.00");
    verifyNoInteractions(movementRepository);
  }

  @Test
  void rejectsDuplicateCodeIgnoringCase() {
    when(productRepository.existsByCompanyIdAndCodeIgnoreCase(companyId, "sku-1")).thenReturn(true);

    assertThatThrownBy(
            () ->
                productService.createProduct(
                    companyId,
                    request(
                        ProductKind.PRODUCT,
                        " sku-1 ",
                        "Duplicate",
                        null,
                        null,
                        null,
                        "UN",
                        "1.0000",
                        "10.00",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Product or service code already exists.");

    verifyNoInteractions(movementRepository, invoiceLineItemRepository);
  }

  @Test
  void rejectsUnsupportedUnit() {
    assertThatThrownBy(
            () ->
                productService.createProduct(
                    companyId,
                    request(
                        ProductKind.SERVICE,
                        "SRV-UNIT",
                        "Consulting",
                        null,
                        null,
                        null,
                        "INVALID",
                        null,
                        "100.00",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("Unsupported unit");

    verifyNoInteractions(productRepository, movementRepository, invoiceLineItemRepository);
  }

  @Test
  void rejectsInventoryMovementThatWouldMakeStockNegative() {
    UUID id = UUID.randomUUID();
    ProductModel product = product(id, "1.0000");
    when(productRepository.findByIdAndCompanyIdForUpdate(id, companyId))
        .thenReturn(Optional.of(product));

    assertThatThrownBy(
            () ->
                productService.createMovement(
                    companyId,
                    id,
                    new InventoryMovementRequest(new BigDecimal("-1.0001"), "Correction"),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Inventory quantity cannot be negative.");

    assertThat(product.getQuantityOnHand()).isEqualByComparingTo("1.0000");
    verifyNoInteractions(movementRepository, auditService);
  }

  @Test
  void recordsStockAdjustmentAndUpdatesCurrentQuantity() {
    UUID id = UUID.randomUUID();
    ProductModel product = product(id, "1.0000");
    when(productRepository.findByIdAndCompanyIdForUpdate(id, companyId))
        .thenReturn(Optional.of(product));
    when(productRepository.save(product)).thenReturn(product);
    when(movementRepository.save(any(InventoryMovementModel.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    InventoryMovementResponse response =
        productService.createMovement(
            companyId,
            id,
            new InventoryMovementRequest(new BigDecimal("2.2500"), "  Purchase received  "),
            actorId);

    assertThat(product.getQuantityOnHand()).isEqualByComparingTo("3.2500");
    assertThat(response.quantityDelta()).isEqualTo("2.2500");
    assertThat(response.reason()).isEqualTo("Purchase received");
    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.INVENTORY_MOVEMENT_CREATED,
            "INVENTORY_MOVEMENT",
            response.id());
  }

  @Test
  void importsInvoiceLineBatchWithProductAndServiceQuantitiesPreservingVerbatimDescriptions() {
    when(productRepository.save(any(ProductModel.class)))
        .thenAnswer(
            invocation -> {
              ProductModel product = invocation.getArgument(0);
              product.setId(UUID.randomUUID());
              return product;
            });
    when(movementRepository.save(any(InventoryMovementModel.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(invoiceLineItemRepository.save(any(InvoiceLineItemModel.class)))
        .thenAnswer(
            invocation -> {
              InvoiceLineItemModel lineItem = invocation.getArgument(0);
              lineItem.setId(UUID.randomUUID());
              return lineItem;
            });

    var imported =
        productService.importInvoiceLines(
            companyId,
            new InvoiceLineBatchImportRequest(
                java.util.List.of(
                    request(
                        ProductKind.PRODUCT,
                        " 00042 ",
                        "  NF-e Item 01: Cabo HDMI 2.1  ",
                        "08544429",
                        "000",
                        "5102",
                        "UN",
                        "3.0000",
                        "45.5000",
                        "136.5000",
                        "0.0000",
                        "136.5000",
                        "24.5700",
                        "6.8250",
                        null,
                        null),
                    request(
                        ProductKind.SERVICE,
                        " SRV-009 ",
                        "  NFS-e Item 02: Instalação técnica especializada  ",
                        null,
                        null,
                        null,
                        "HR",
                        "2.5000",
                        "120.0000",
                        "290.0000",
                        "10.0000",
                        null,
                        null,
                        null,
                        "290.0000",
                        "14.5000"))),
            actorId);

    assertThat(imported).hasSize(2);
    InvoiceLineItemResponse productLine = imported.get(0);
    assertThat(productLine.kind()).isEqualTo(ProductKind.PRODUCT);
    assertThat(productLine.code()).isEqualTo("00042");
    assertThat(productLine.description()).isEqualTo("  NF-e Item 01: Cabo HDMI 2.1  ");
    assertThat(productLine.ncm()).isEqualTo("08544429");
    assertThat(productLine.quantity()).isEqualTo("3.0000");
    assertThat(productLine.totalPrice()).isEqualTo("136.5000");
    assertThat(productLine.issqnBase()).isNull();

    InvoiceLineItemResponse serviceLine = imported.get(1);
    assertThat(serviceLine.kind()).isEqualTo(ProductKind.SERVICE);
    assertThat(serviceLine.code()).isEqualTo("SRV-009");
    assertThat(serviceLine.description())
        .isEqualTo("  NFS-e Item 02: Instalação técnica especializada  ");
    assertThat(serviceLine.quantity()).isEqualTo("2.5000");
    assertThat(serviceLine.unitPrice()).isEqualTo("120.0000");
    assertThat(serviceLine.totalPrice()).isEqualTo("290.0000");
    assertThat(serviceLine.discount()).isEqualTo("10.0000");
    assertThat(serviceLine.issqnBase()).isEqualTo("290.0000");
    assertThat(serviceLine.issqnValue()).isEqualTo("14.5000");
    assertThat(serviceLine.ncm()).isNull();

    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.INVOICE_LINE_ITEM_IMPORTED,
            "INVOICE_LINE_ITEM",
            productLine.id());
    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.INVOICE_LINE_ITEM_IMPORTED,
            "INVOICE_LINE_ITEM",
            serviceLine.id());
  }

  @Test
  void rejectsServiceInvoiceLineWithProductTaxFields() {
    assertThatThrownBy(
            () ->
                productService.importInvoiceLines(
                    companyId,
                    new InvoiceLineBatchImportRequest(
                        java.util.List.of(
                            request(
                                ProductKind.SERVICE,
                                "SRV-ERR",
                                "Invalid service line",
                                "12345678",
                                null,
                                null,
                                "HR",
                                "1.0000",
                                "100.0000",
                                "100.0000",
                                null,
                                null,
                                null,
                                null,
                                "100.0000",
                                "5.0000"))),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Product tax fields are only available for products.");

    verifyNoInteractions(productRepository, movementRepository, invoiceLineItemRepository);
  }

  @Test
  void deactivatesProductWhilePreservingMovementHistoryAccess() {
    UUID id = UUID.randomUUID();
    ProductModel existing = product(id, "4.0000");
    when(productRepository.findByIdAndCompanyId(id, companyId)).thenReturn(Optional.of(existing));
    when(productRepository.save(existing)).thenReturn(existing);
    var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
    InventoryMovementModel movement =
        new InventoryMovementModel(existing, new BigDecimal("4.0000"), "Initial stock", actorId);
    when(movementRepository.findByCompanyIdAndProductId(companyId, id, pageable))
        .thenReturn(
            new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(movement), pageable, 1));

    ProductResponse deactivated = productService.deactivateProduct(companyId, id, actorId);
    var movements = productService.getMovements(companyId, id, pageable);

    assertThat(deactivated.active()).isFalse();
    assertThat(deactivated.quantity()).isEqualTo("4.0000");
    assertThat(movements.getTotalElements()).isEqualTo(1);
    assertThat(movements.getContent().get(0).quantityDelta()).isEqualTo("4.0000");
    verify(auditService)
        .record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.PRODUCT_DEACTIVATED,
            "PRODUCT",
            id);
  }

  private ProductModel product(UUID id, String quantity) {
    ProductModel product = new ProductModel();
    product.setId(id);
    product.setCompanyId(companyId);
    product.setKind(ProductKind.PRODUCT);
    product.setDescription("Physical product");
    product.setQuantityOnHand(new BigDecimal(quantity));
    return product;
  }

  private ProductRequest request(
      ProductKind kind,
      String code,
      String description,
      String ncm,
      String cstCsosn,
      String cfop,
      String unit,
      String quantity,
      String unitPrice,
      String totalPrice,
      String discount,
      String icmsBase,
      String icmsValue,
      String ipiValue,
      String issqnBase,
      String issqnValue) {
    return new ProductRequest(
        kind,
        code,
        description,
        ncm,
        cstCsosn,
        cfop,
        unit,
        decimal(quantity),
        decimal(unitPrice),
        decimal(totalPrice),
        decimal(discount),
        decimal(icmsBase),
        decimal(icmsValue),
        decimal(ipiValue),
        decimal(issqnBase),
        decimal(issqnValue));
  }

  private BigDecimal decimal(String value) {
    return value == null ? null : new BigDecimal(value);
  }
}
