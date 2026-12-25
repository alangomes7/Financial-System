package br.com.financial.inventory.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.inventory.dto.CreateStockMovementRequest;
import br.com.financial.inventory.dto.StockMovementResponse;
import br.com.financial.inventory.dto.StockValidationItemRequest;
import br.com.financial.inventory.dto.StockValidationResult;
import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.mapper.StockMovementMapper;
import br.com.financial.inventory.repository.StockMovementRepository;
import br.com.financial.product.entity.Product;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.security.TenantAccessGuard;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class InventoryService {

  private final ProductRepository productRepository;
  private final StockMovementRepository stockMovementRepository;
  private final InventoryValidationService inventoryValidationService;
  private final StockMovementMapper stockMovementMapper;
  private final StockMovementRetentionCleanupService retentionCleanupService;
  private final TenantAccessGuard tenantAccessGuard;

  public void recordInitialStock(UUID companyId, Product product, int initialQuantity) {
    if (initialQuantity <= 0) {
      return;
    }
    StockMovement movement =
        buildMovement(
            companyId,
            product.getId(),
            null,
            StockMovementType.ADJUSTMENT,
            initialQuantity,
            0,
            initialQuantity,
            "Initial stock");
    stockMovementRepository.save(movement);
  }

  @Transactional
  public StockMovementResponse recordManualMovement(CreateStockMovementRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    if (request.movementType() == StockMovementType.SALE
        || request.movementType() == StockMovementType.CANCELLATION) {
      throw new BadRequestException(
          "Movement types SALE and CANCELLATION are managed automatically by sales operations");
    }

    Product product =
        productRepository
            .findByIdAndCompanyIdForUpdate(request.productId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

    int previousQuantity = product.getQuantity();
    int newQuantity =
        inventoryValidationService.validateAndCalculateNewQuantity(
            request.movementType(),
            request.quantityChange(),
            previousQuantity,
            product.getName());

    product.setQuantity(newQuantity);
    productRepository.save(product);

    StockMovement movement =
        buildMovement(
            companyId,
            product.getId(),
            null,
            request.movementType(),
            request.quantityChange(),
            previousQuantity,
            newQuantity,
            trimToNull(request.reason()));

    movement = stockMovementRepository.save(movement);
    return stockMovementMapper.toResponse(movement);
  }

  @Transactional
  public StockMovementResponse deductStock(
      UUID companyId, UUID productId, int quantity, UUID reservationId, String reason) {
    if (quantity <= 0) {
      throw new BadRequestException("Deduction quantity must be greater than zero");
    }

    Product product =
        productRepository
            .findByIdAndCompanyIdForUpdate(productId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

    int previousQuantity = product.getQuantity();
    int quantityChange = -quantity;
    int newQuantity =
        inventoryValidationService.validateAndCalculateNewQuantity(
            StockMovementType.SALE, quantityChange, previousQuantity, product.getName());

    product.setQuantity(newQuantity);
    productRepository.save(product);

    StockMovement movement =
        buildMovement(
            companyId,
            product.getId(),
            reservationId,
            StockMovementType.SALE,
            quantityChange,
            previousQuantity,
            newQuantity,
            trimToNull(reason));

    movement = stockMovementRepository.save(movement);
    return stockMovementMapper.toResponse(movement);
  }

  @Transactional
  public StockMovementResponse restoreStock(
      UUID companyId, UUID productId, int quantity, UUID saleId, String reason) {
    if (quantity <= 0) {
      throw new BadRequestException("Restoration quantity must be greater than zero");
    }

    Product product =
        productRepository
            .findByIdAndCompanyIdForUpdate(productId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

    int previousQuantity = product.getQuantity();
    int newQuantity =
        inventoryValidationService.validateAndCalculateNewQuantity(
            StockMovementType.CANCELLATION, quantity, previousQuantity, product.getName());

    product.setQuantity(newQuantity);
    productRepository.save(product);

    StockMovement movement =
        buildMovement(
            companyId,
            product.getId(),
            saleId,
            StockMovementType.CANCELLATION,
            quantity,
            previousQuantity,
            newQuantity,
            trimToNull(reason));

    movement = stockMovementRepository.save(movement);
    return stockMovementMapper.toResponse(movement);
  }

  @Transactional
  public void deductStockForSale(
      UUID companyId, UUID saleId, Map<UUID, Integer> quantitiesByProductId) {
    applyBatchStockChange(
        companyId,
        saleId,
        quantitiesByProductId,
        StockMovementType.SALE,
        -1,
        "Sale confirmation",
        false);
  }

  @Transactional
  public void restoreStockForSale(
      UUID companyId, UUID saleId, Map<UUID, Integer> quantitiesByProductId) {
    applyBatchStockChange(
        companyId,
        saleId,
        quantitiesByProductId,
        StockMovementType.CANCELLATION,
        1,
        "Sale cancellation",
        true);
  }

  @Transactional
  public void allocateStockForReservation(
      UUID companyId, UUID reservationId, Map<UUID, Integer> quantitiesByProductId) {
    String shortId = reservationId.toString().substring(0, 8).toUpperCase();
    applyBatchStockChange(
        companyId,
        reservationId,
        quantitiesByProductId,
        StockMovementType.SALE,
        -1,
        "Reservation #" + shortId + " allocation",
        false);
  }

  @Transactional
  public void releaseStockForReservation(
      UUID companyId, UUID reservationId, Map<UUID, Integer> quantitiesByProductId) {
    String shortId = reservationId.toString().substring(0, 8).toUpperCase();
    applyBatchStockChange(
        companyId,
        reservationId,
        quantitiesByProductId,
        StockMovementType.CANCELLATION,
        1,
        "Reservation #" + shortId + " cancellation",
        true);
  }

  private void applyBatchStockChange(
      UUID companyId,
      UUID saleId,
      Map<UUID, Integer> quantitiesByProductId,
      StockMovementType movementType,
      int sign,
      String reason,
      boolean includeDeletedProducts) {
    if (quantitiesByProductId == null || quantitiesByProductId.isEmpty()) {
      return;
    }

    Map<UUID, Integer> sortedQuantities = new TreeMap<>(quantitiesByProductId);
    List<Product> lockedProducts =
        includeDeletedProducts
            ? productRepository.findAllByIdInAndCompanyIdForUpdateIncludingDeleted(
                sortedQuantities.keySet(), companyId)
            : productRepository.findAllByIdInAndCompanyIdForUpdate(
                sortedQuantities.keySet(), companyId);

    Map<UUID, Product> productsById =
        lockedProducts.stream().collect(Collectors.toMap(Product::getId, Function.identity()));

    if (productsById.size() != sortedQuantities.size()) {
      throw new ConflictException("One or more products in this sale are no longer active");
    }

    List<Product> updatedProducts = new ArrayList<>(sortedQuantities.size());
    List<StockMovement> movements = new ArrayList<>(sortedQuantities.size());

    for (Map.Entry<UUID, Integer> entry : sortedQuantities.entrySet()) {
      Integer qty = entry.getValue();
      if (qty == null || qty <= 0) {
        throw new BadRequestException("Sale item quantity must be greater than zero");
      }
      Product product = productsById.get(entry.getKey());
      int previousQuantity = product.getQuantity();
      int quantityChange = sign * qty;
      int newQuantity =
          inventoryValidationService.validateAndCalculateNewQuantity(
              movementType, quantityChange, previousQuantity, product.getName());

      product.setQuantity(newQuantity);
      updatedProducts.add(product);
      movements.add(
          buildMovement(
              companyId,
              product.getId(),
              saleId,
              movementType,
              quantityChange,
              previousQuantity,
              newQuantity,
              reason));
    }

    productRepository.saveAll(updatedProducts);
    stockMovementRepository.saveAll(movements);
  }

  @Transactional(readOnly = true)
  public List<StockValidationResult> validateStockAvailability(
      List<StockValidationItemRequest> items) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Map<UUID, Integer> requestedByProduct = new LinkedHashMap<>();
    for (StockValidationItemRequest item : items) {
      requestedByProduct.merge(item.productId(), item.requestedQuantity(), Integer::sum);
    }

    List<Product> products =
        productRepository.findAllByIdInAndCompanyIdAndDeletedAtIsNull(
            requestedByProduct.keySet(), companyId);
    Map<UUID, Product> productsById =
        products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));

    List<StockValidationResult> results = new ArrayList<>(requestedByProduct.size());
    for (Map.Entry<UUID, Integer> entry : requestedByProduct.entrySet()) {
      Product product = productsById.get(entry.getKey());
      if (product == null) {
        throw new ResourceNotFoundException("Product not found");
      }
      int available = product.getQuantity();
      int requested = entry.getValue();
      results.add(
          new StockValidationResult(
              product.getId(),
              product.getName(),
              available,
              requested,
              available >= requested));
    }
    return results;
  }

  @Transactional(readOnly = true)
  public List<StockMovementResponse> listMovements(
      UUID productId, StockMovementType movementType) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    if (productId != null && !productRepository.existsByIdAndCompanyId(productId, companyId)) {
      throw new ResourceNotFoundException("Product not found");
    }

    java.time.Instant retentionCutoff =
        retentionCleanupService.resolveReportRetentionCutoff(companyId);

    List<StockMovement> movements;
    if (productId != null && movementType != null) {
      movements =
          stockMovementRepository
              .findAllByCompanyIdAndProductIdAndMovementTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                  companyId, productId, movementType, retentionCutoff);
    } else if (productId != null) {
      movements =
          stockMovementRepository
              .findAllByCompanyIdAndProductIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                  companyId, productId, retentionCutoff);
    } else if (movementType != null) {
      movements =
          stockMovementRepository
              .findAllByCompanyIdAndMovementTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                  companyId, movementType, retentionCutoff);
    } else {
      movements =
          stockMovementRepository
              .findAllByCompanyIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                  companyId, retentionCutoff);
    }

    return movements.stream().map(stockMovementMapper::toResponse).toList();
  }

  private static StockMovement buildMovement(
      UUID companyId,
      UUID productId,
      UUID reservationId,
      StockMovementType type,
      int quantityChange,
      int previousQuantity,
      int newQuantity,
      String reason) {
    StockMovement movement = new StockMovement();
    movement.setCompanyId(companyId);
    movement.setProductId(productId);
    movement.setReservationId(reservationId);
    movement.setMovementType(type);
    movement.setQuantityChange(quantityChange);
    movement.setPreviousQuantity(previousQuantity);
    movement.setNewQuantity(newQuantity);
    movement.setReason(reason);
    return movement;
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
