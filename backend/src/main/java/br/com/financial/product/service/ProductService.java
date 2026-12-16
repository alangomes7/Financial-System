package br.com.financial.product.service;

import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.inventory.service.InventoryService;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.dto.UpdateProductRequest;
import br.com.financial.product.entity.Product;
import br.com.financial.product.mapper.ProductMapper;
import br.com.financial.product.repository.ProductRepository;
import br.com.financial.security.TenantAccessGuard;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ProductService {

  private final ProductRepository productRepository;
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
    UUID companyId = tenantAccessGuard.requireTenantId();
    List<Product> products =
        StringUtils.hasText(search)
            ? productRepository
                .findAllByCompanyIdAndDeletedAtIsNullAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
                    companyId, search.trim())
            : productRepository.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId);
    return products.stream().map(productMapper::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public ProductResponse getProduct(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product = findActiveProduct(id, companyId);
    return productMapper.toResponse(product);
  }

  @Transactional
  public ProductResponse updateProduct(UUID id, UpdateProductRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product = findActiveProduct(id, companyId);

    product.setName(request.name().trim());
    product.setPrice(request.price().setScale(2, RoundingMode.UNNECESSARY));

    product = productRepository.save(product);
    return productMapper.toResponse(product);
  }

  @Transactional
  public void deleteProduct(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Product product = findActiveProduct(id, companyId);
    product.setDeletedAt(Instant.now());
    productRepository.save(product);
  }

  private Product findActiveProduct(UUID id, UUID companyId) {
    return productRepository
        .findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
  }
}
