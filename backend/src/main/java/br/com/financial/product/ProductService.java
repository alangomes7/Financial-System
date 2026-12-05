package br.com.financial.product;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

  private final ProductRepository productRepository;
  private final InventoryMovementRepository movementRepository;
  private final InvoiceLineItemRepository invoiceLineItemRepository;
  private final AuditService auditService;

  public ProductService(
      ProductRepository productRepository,
      InventoryMovementRepository movementRepository,
      InvoiceLineItemRepository invoiceLineItemRepository,
      AuditService auditService) {
    this.productRepository = productRepository;
    this.movementRepository = movementRepository;
    this.invoiceLineItemRepository = invoiceLineItemRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public Page<ProductResponse> getProducts(
      UUID companyId, String search, Boolean active, Pageable pageable) {
    return productRepository
        .searchProducts(companyId, normalizeOptional(search), active, pageable)
        .map(this::toResponse);
  }

  @Transactional(readOnly = true)
  public ProductResponse getProductById(UUID companyId, UUID id) {
    return toResponse(findProduct(companyId, id));
  }

  @Transactional
  public ProductResponse createProduct(UUID companyId, ProductRequest request, UUID actorId) {
    ProductModel product = new ProductModel();
    product.setCompanyId(companyId);
    applyRequest(product, request);
    product.setActive(true);

    product.setQuantityOnHand(request.quantity());

    ProductModel savedProduct = productRepository.save(product);
    if (savedProduct.getQuantityOnHand().signum() > 0) {
      InventoryMovementModel initialMovement =
          movementRepository.save(
              new InventoryMovementModel(
                  savedProduct, savedProduct.getQuantityOnHand(), "Initial stock", actorId));
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.INVENTORY_MOVEMENT_CREATED,
          "INVENTORY_MOVEMENT",
          initialMovement.getId());
    }
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PRODUCT_CREATED,
        "PRODUCT",
        savedProduct.getId());
    return toResponse(savedProduct);
  }

  @Transactional
  public ProductResponse updateProduct(
      UUID companyId, UUID id, ProductRequest request, UUID actorId) {
    ProductModel product =
        productRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
    BigDecimal previousQuantity = product.getQuantityOnHand();
    applyRequest(product, request);
    ProductModel updatedProduct = productRepository.save(product);
    BigDecimal quantityDelta = updatedProduct.getQuantityOnHand().subtract(previousQuantity);
    if (quantityDelta.signum() != 0) {
      InventoryMovementModel movement =
          movementRepository.save(
              new InventoryMovementModel(
                  updatedProduct, quantityDelta, "Manual stock adjustment", actorId));
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.INVENTORY_MOVEMENT_CREATED,
          "INVENTORY_MOVEMENT",
          movement.getId());
    }
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PRODUCT_UPDATED,
        "PRODUCT",
        updatedProduct.getId());
    return toResponse(updatedProduct);
  }

  @Transactional
  public ProductResponse deactivateProduct(UUID companyId, UUID id, UUID actorId) {
    ProductModel product = findProduct(companyId, id);
    product.setActive(false);
    ProductModel savedProduct = productRepository.save(product);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PRODUCT_DEACTIVATED,
        "PRODUCT",
        savedProduct.getId());
    return toResponse(savedProduct);
  }

  @Transactional(readOnly = true)
  public Page<InventoryMovementResponse> getMovements(
      UUID companyId, UUID productId, Pageable pageable) {
    ProductModel product = findProduct(companyId, productId);
    return movementRepository
        .findByCompanyIdAndProductId(companyId, productId, pageable)
        .map(this::toMovementResponse);
  }

  @Transactional
  public InventoryMovementResponse createMovement(
      UUID companyId, UUID productId, InventoryMovementRequest request, UUID actorId) {
    ProductModel product =
        productRepository
            .findByIdAndCompanyIdForUpdate(productId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Product not found with ID: " + productId));

    BigDecimal delta = request.quantityDelta();
    if (delta.signum() == 0) {
      throw new BusinessRuleException("Quantity change must not be zero.");
    }
    BigDecimal updatedQuantity = product.getQuantityOnHand().add(delta);
    if (updatedQuantity.signum() < 0) {
      throw new BusinessRuleException("Inventory quantity cannot be negative.");
    }

    product.setQuantityOnHand(updatedQuantity);
    productRepository.save(product);
    InventoryMovementModel movement =
        movementRepository.save(
            new InventoryMovementModel(product, delta, request.reason().trim(), actorId));
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.INVENTORY_MOVEMENT_CREATED,
        "INVENTORY_MOVEMENT",
        movement.getId());
    return toMovementResponse(movement);
  }

  @Transactional
  public java.util.List<InvoiceLineItemResponse> importInvoiceLines(
      UUID companyId, InvoiceLineBatchImportRequest request, UUID actorId) {
    java.util.List<InvoiceLineItemResponse> imported = new java.util.ArrayList<>();
    for (InvoiceLineImportItemRequest itemRequest : request.items()) {
      validateUnit(itemRequest.unit());
      validateInvoiceLineFields(itemRequest);
      ProductModel product = new ProductModel();
      product.setCompanyId(companyId);
      String trimmedDescription = itemRequest.description().trim();
      product.setName(
          trimmedDescription.length() > 200
              ? trimmedDescription.substring(0, 200)
              : trimmedDescription);
      product.setQuantityOnHand(
          itemRequest.kind() == ProductKind.PRODUCT && itemRequest.quantity() != null
              ? itemRequest.quantity()
              : BigDecimal.ZERO);
      product.setPrice(itemRequest.unitPrice() == null ? BigDecimal.ZERO : itemRequest.unitPrice());
      product.setActive(true);

      ProductModel savedProduct = productRepository.save(product);
      if (itemRequest.kind() == ProductKind.PRODUCT
          && savedProduct.getQuantityOnHand().signum() > 0) {
        InventoryMovementModel initialMovement =
            movementRepository.save(
                new InventoryMovementModel(
                    savedProduct,
                    savedProduct.getQuantityOnHand(),
                    "Invoice line import",
                    actorId));
        auditService.record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.INVENTORY_MOVEMENT_CREATED,
            "INVENTORY_MOVEMENT",
            initialMovement.getId());
      }
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.PRODUCT_CREATED,
          "PRODUCT",
          savedProduct.getId());

      InvoiceLineItemModel lineItem = new InvoiceLineItemModel();
      lineItem.setCompanyId(companyId);
      lineItem.setProduct(savedProduct);
      lineItem.setKind(itemRequest.kind());
      lineItem.setCode(normalizeOptional(itemRequest.code()));
      lineItem.setDescription(itemRequest.description());
      lineItem.setNcm(normalizeOptional(itemRequest.ncm()));
      lineItem.setCstCsosn(normalizeOptional(itemRequest.cstCsosn()));
      lineItem.setCfop(normalizeOptional(itemRequest.cfop()));
      lineItem.setUnit(normalizeOptional(itemRequest.unit()));
      lineItem.setQuantity(itemRequest.quantity());
      lineItem.setUnitPrice(itemRequest.unitPrice());
      lineItem.setTotalPrice(itemRequest.totalPrice());
      lineItem.setDiscount(itemRequest.discount());
      lineItem.setIcmsBase(itemRequest.icmsBase());
      lineItem.setIcmsValue(itemRequest.icmsValue());
      lineItem.setIpiValue(itemRequest.ipiValue());
      lineItem.setIssqnBase(itemRequest.issqnBase());
      lineItem.setIssqnValue(itemRequest.issqnValue());
      lineItem.setActorId(actorId);

      InvoiceLineItemModel savedLine = invoiceLineItemRepository.save(lineItem);
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.INVOICE_LINE_ITEM_IMPORTED,
          "INVOICE_LINE_ITEM",
          savedLine.getId());
      imported.add(toInvoiceLineResponse(savedLine));
    }
    return imported;
  }

  @Transactional(readOnly = true)
  public Page<InvoiceLineItemResponse> getInvoiceLines(
      UUID companyId, UUID productId, Pageable pageable) {
    findProduct(companyId, productId);
    return invoiceLineItemRepository
        .findByCompanyIdAndProductId(companyId, productId, pageable)
        .map(this::toInvoiceLineResponse);
  }

  private ProductModel findProduct(UUID companyId, UUID id) {
    return productRepository
        .findByIdAndCompanyId(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
  }

  private void validateUnit(String value) {
    String unit = normalizeOptional(value);
    if (unit != null && !ProductUnit.isSupported(unit)) {
      throw new BusinessRuleException(
          "Unsupported unit. Use one of: " + ProductUnit.supportedCodes());
    }
  }

  private void validateInvoiceLineFields(InvoiceLineImportItemRequest request) {
    if (request.kind() == ProductKind.PRODUCT
        && (request.issqnBase() != null || request.issqnValue() != null)) {
      throw new BusinessRuleException("ISSQN fields are only available for services.");
    }
    if (request.kind() == ProductKind.SERVICE
        && (request.ncm() != null
            || request.cstCsosn() != null
            || request.cfop() != null
            || request.icmsBase() != null
            || request.icmsValue() != null
            || request.ipiValue() != null)) {
      throw new BusinessRuleException("Product tax fields are only available for products.");
    }
  }

  private void applyRequest(ProductModel product, ProductRequest request) {
    product.setName(request.name().trim());
    product.setQuantityOnHand(request.quantity());
    product.setPrice(request.price());
  }

  private String normalizeOptional(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private ProductResponse toResponse(ProductModel model) {
    return new ProductResponse(
        model.getId(),
        model.getName(),
        decimalString(model.getQuantityOnHand()),
        decimalString(model.getPrice()),
        model.isActive(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }

  private InventoryMovementResponse toMovementResponse(InventoryMovementModel model) {
    return new InventoryMovementResponse(
        model.getId(),
        model.getProduct().getId(),
        decimalString(model.getQuantityDelta()),
        model.getReason(),
        model.getActorId(),
        model.getOccurredAt());
  }

  private InvoiceLineItemResponse toInvoiceLineResponse(InvoiceLineItemModel model) {
    return new InvoiceLineItemResponse(
        model.getId(),
        model.getProduct().getId(),
        model.getKind(),
        model.getCode(),
        model.getDescription(),
        model.getNcm(),
        model.getCstCsosn(),
        model.getCfop(),
        model.getUnit(),
        decimalString(model.getQuantity()),
        decimalString(model.getUnitPrice()),
        decimalString(model.getTotalPrice()),
        decimalString(model.getDiscount()),
        decimalString(model.getIcmsBase()),
        decimalString(model.getIcmsValue()),
        decimalString(model.getIpiValue()),
        decimalString(model.getIssqnBase()),
        decimalString(model.getIssqnValue()),
        model.getActorId(),
        model.getImportedAt());
  }

  private String decimalString(BigDecimal value) {
    return value == null ? null : value.toPlainString();
  }
}
