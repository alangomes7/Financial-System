package br.com.financial.product.mapper;

import br.com.financial.product.dto.ProductResponse;
import br.com.financial.product.entity.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

  public ProductResponse toResponse(Product product) {
    return new ProductResponse(
        product.getId(),
        product.getName(),
        product.getQuantity(),
        product.getPrice(),
        product.getCreatedAt(),
        product.getUpdatedAt());
  }
}
