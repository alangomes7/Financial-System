package br.com.financial.product;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductRepository extends JpaRepository<ProductModel, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT p FROM ProductModel p WHERE p.id = :id")
  Optional<ProductModel> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      """
      SELECT p FROM ProductModel p
      WHERE (:kind IS NULL OR p.kind = :kind)
        AND (:active IS NULL OR p.active = :active)
        AND (
          :search IS NULL
          OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (p.code IS NOT NULL AND LOWER(p.code) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<ProductModel> searchProducts(
      @Param("search") String search,
      @Param("kind") ProductKind kind,
      @Param("active") Boolean active,
      Pageable pageable);
}
