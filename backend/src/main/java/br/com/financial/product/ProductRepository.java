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

  Optional<ProductModel> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByCompanyIdAndCodeIgnoreCase(UUID companyId, String code);

  boolean existsByCompanyIdAndCodeIgnoreCaseAndIdNot(UUID companyId, String code, UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT p FROM ProductModel p WHERE p.id = :id AND p.companyId = :companyId")
  Optional<ProductModel> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Query(
      """
      SELECT p FROM ProductModel p
      WHERE p.companyId = :companyId
        AND (:kind IS NULL OR p.kind = :kind)
        AND (:active IS NULL OR p.active = :active)
        AND (
          :search IS NULL
          OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (p.code IS NOT NULL AND LOWER(p.code) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<ProductModel> searchProducts(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("kind") ProductKind kind,
      @Param("active") Boolean active,
      Pageable pageable);
}
