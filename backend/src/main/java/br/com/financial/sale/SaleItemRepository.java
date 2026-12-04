package br.com.financial.sale;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SaleItemRepository extends JpaRepository<SaleItemModel, UUID> {

  @EntityGraph(attributePaths = {"product"})
  List<SaleItemModel> findByCompanyIdAndSaleIdOrderByCreatedAtAsc(UUID companyId, UUID saleId);
}
