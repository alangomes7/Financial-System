package br.com.financial.sale;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SaleInstallmentScheduleRepository
    extends JpaRepository<SaleInstallmentScheduleModel, UUID> {

  List<SaleInstallmentScheduleModel> findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
      UUID companyId, UUID saleId);
}
