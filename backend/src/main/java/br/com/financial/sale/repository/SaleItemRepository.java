package br.com.financial.sale.repository;

import br.com.financial.sale.entity.SaleItem;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleItemRepository extends JpaRepository<SaleItem, UUID> {

  List<SaleItem> findAllByCompanyIdAndSaleIdOrderByIdAsc(UUID companyId, UUID saleId);

  List<SaleItem> findAllByCompanyIdAndSaleIdInOrderBySaleIdAscIdAsc(
      UUID companyId, Collection<UUID> saleIds);

  boolean existsByCompanyIdAndProductId(UUID companyId, UUID productId);

  @Query("SELECT DISTINCT si.productId FROM SaleItem si WHERE si.companyId = :companyId")
  Set<UUID> findDistinctProductIdsByCompanyId(@Param("companyId") UUID companyId);
}
