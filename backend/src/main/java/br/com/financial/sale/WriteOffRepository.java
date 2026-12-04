package br.com.financial.sale;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WriteOffRepository extends JpaRepository<WriteOffModel, UUID> {

  Optional<WriteOffModel> findByCompanyIdAndReceivableId(UUID companyId, UUID receivableId);

  List<WriteOffModel> findByCompanyIdAndReceivableSaleId(UUID companyId, UUID saleId);
}
