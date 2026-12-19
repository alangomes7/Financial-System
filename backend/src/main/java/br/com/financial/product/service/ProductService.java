package br.com.financial.product.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.dto.UpdateProductRequest;
import br.com.financial.product.entity.Product;
import br.com.financial.product.mapper.ProductMapper;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.reservation.repository.ReservationItemRepository;
import br.com.financial.sale.repository.SaleItemRepository;
import br.com.financial.security.TenantAccessGuard;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ProductService {

  private static final String DELETION_PROTECTED_MESSAGE =
      "This record cannot be permanently deleted because it has associated sales, reservations, or historical transactions. You can deactivate it instead.";

  private final ProductRepository productRepository;
  private final SaleItemRepository saleItemRepository;
  private final ReservationItemRepository reservationItemRepository;
  private final ProductMapper productMapper;
  private final InventoryService inventoryService;
  private final TenantAccessGuard tenantAccessGuard;

  @Transactional
  public ProductResponse createProduct(CreateProductRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Product product = new Product();
    product.setCompanyId(companyId);
    product.setName(request.name().trim());
    product.setQuantity(request.quantity());
    product.setPrice(request.price().setScale(2, RoundingMode.UNNECESSARY));

    product = productRepository.save(product);
    inventoryService.recordInitialStock(companyId, product, request.quantity());
    return productMapper.toResponse(product);
  }

  @Transactional(readOnly = true)
  public List<ProductResponse> listProducts(String search) {
    return listProducts(search, false);
  }

  @Transactional(readOnly = true)
  public List<ProductResponse> listProducts(String search, boolean includeInactive) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Product> products;
    if (StringUtils.hasText(search)) {
      String trimmed = search.trim();
      products =
          includeInactive
              ? productRepository
                  .findAllByCompanyIdAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
                      companyId, trimmed)
              : productRepository
                  .findAllByCompanyIdAndDeletedAtIsNullAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
                      companyId, trimmed);
    } else {
      products =
          includeInactive
              ? productRepository.findAllByCompanyIdOrderByCreatedAtDesc(companyId)
              : productRepository.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                  companyId);
    }
    Set<UUID> productsWithHistory = findProductIdsWithHistory(companyId);
    return products.stream()
        .map(p -> productMapper.toResponse(p, productsWithHistory.contains(p.getId())))
        .toList();
  }

  @Transactional(readOnly = true)
  public ProductResponse getProduct(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product =
        productRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    return productMapper.toResponse(product, hasHistoricalRecords(companyId, id));
  }

  @Transactional
  public ProductResponse updateProduct(UUID id, UpdateProductRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product = findActiveProduct(id, companyId);

    product.setName(request.name().trim());
    product.setPrice(request.price().setScale(2, RoundingMode.UNNECESSARY));

    product = productRepository.save(product);
    return productMapper.toResponse(product, hasHistoricalRecords(companyId, id));
  }

  @Transactional
  public void deleteProduct(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product = findActiveProduct(id, companyId);
    if (hasHistoricalRecords(companyId, id)) {
      throw new ConflictException(DELETION_PROTECTED_MESSAGE);
    }
    product.setDeletedAt(Instant.now());
    productRepository.save(product);
  }

  @Transactional
  public ProductResponse deactivateProduct(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product =
        productRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    if (product.getDeletedAt() == null) {
      product.setDeletedAt(Instant.now());
      product = productRepository.save(product);
    }
    return productMapper.toResponse(product, hasHistoricalRecords(companyId, id));
  }

  private boolean hasHistoricalRecords(UUID companyId, UUID productId) {
    return saleItemRepository.existsByCompanyIdAndProductId(companyId, productId)
        || reservationItemRepository.existsByCompanyIdAndProductId(companyId, productId);
  }

  private Set<UUID> findProductIdsWithHistory(UUID companyId) {
    Set<UUID> ids = new HashSet<>();
    ids.addAll(saleItemRepository.findDistinctProductIdsByCompanyId(companyId));
    ids.addAll(reservationItemRepository.findDistinctProductIdsByCompanyId(companyId));
    return ids;
  }

  private Product findActiveProduct(UUID id, UUID companyId) {
    return productRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
  }
}
