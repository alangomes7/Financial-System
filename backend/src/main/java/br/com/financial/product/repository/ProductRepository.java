package br.com.financial.product.repository;

import br.com.financial.product.entity.Product;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID> {

  Optional<Product> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);

  Optional<Product> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByIdAndCompanyId(UUID id, UUID companyId);

  List<Product> findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId);

  List<Product> findAllByCompanyIdOrderByCreatedAtDesc(UUID companyId);

  List<Product> findAllByCompanyIdAndDeletedAtIsNullAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
      UUID companyId, String name);

  List<Product> findAllByCompanyIdAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
      UUID companyId, String name);

  List<Product> findAllByIdInAndCompanyIdAndDeletedAtIsNull(
      Collection<UUID> ids, UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      SELECT p FROM Product p
      WHERE p.id = :id
        AND p.companyId = :companyId
        AND p.deletedAt IS NULL
      """)
  Optional<Product> findByIdAndCompanyIdForUpdate(
      @Param("id") UUID id, @Param("companyId") UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      SELECT p FROM Product p
      WHERE p.id IN :ids
        AND p.companyId = :companyId
        AND p.deletedAt IS NULL
      ORDER BY p.id ASC
      """)
  List<Product> findAllByIdInAndCompanyIdForUpdate(
      @Param("ids") Collection<UUID> ids, @Param("companyId") UUID companyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      SELECT p FROM Product p
      WHERE p.id IN :ids
        AND p.companyId = :companyId
      ORDER BY p.id ASC
      """)
  List<Product> findAllByIdInAndCompanyIdForUpdateIncludingDeleted(
      @Param("ids") Collection<UUID> ids, @Param("companyId") UUID companyId);
}
