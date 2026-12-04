package br.com.financial.product;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InvoiceLineItemRepository extends JpaRepository<InvoiceLineItemModel, UUID> {

  Page<InvoiceLineItemModel> findByCompanyIdAndProductId(
      UUID companyId, UUID productId, Pageable pageable);
}
