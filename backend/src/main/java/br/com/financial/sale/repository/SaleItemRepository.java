package br.com.financial.sale.repository;

import br.com.financial.sale.entity.SaleItem;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleItemRepository extends JpaRepository<SaleItem, UUID> {

  List<SaleItem> findAllByCompanyIdAndSaleIdOrderByIdAsc(UUID companyId, UUID saleId);

  List<SaleItem> findAllByCompanyIdAndSaleIdInOrderBySaleIdAscIdAsc(
      UUID companyId, Collection<UUID> saleIds);
}
