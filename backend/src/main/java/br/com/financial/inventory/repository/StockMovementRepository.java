package br.com.financial.inventory.repository;

import br.com.financial.inventory.entity.StockMovement;
import br.com.financial.inventory.entity.StockMovementType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {

  List<StockMovement> findAllByCompanyIdOrderByCreatedAtDesc(UUID companyId);

  List<StockMovement> findAllByCompanyIdAndProductIdOrderByCreatedAtDesc(
      UUID companyId, UUID productId);

  List<StockMovement> findAllByCompanyIdAndMovementTypeOrderByCreatedAtDesc(
      UUID companyId, StockMovementType movementType);

  List<StockMovement> findAllByCompanyIdAndProductIdAndMovementTypeOrderByCreatedAtDesc(
      UUID companyId, UUID productId, StockMovementType movementType);

  void deleteAllByCompanyIdAndReservationId(UUID companyId, UUID reservationId);

  void deleteAllByCompanyIdAndProductId(UUID companyId, UUID productId);
}
