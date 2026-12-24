package br.com.financial.inventory.mapper;

import br.com.financial.inventory.dto.StockMovementResponse;
import br.com.financial.inventory.entity.StockMovement;
import org.springframework.stereotype.Component;

@Component
public class StockMovementMapper {

  public StockMovementResponse toResponse(StockMovement movement) {
    return new StockMovementResponse(
        movement.getId(),
        movement.getProductId(),
        movement.getReservationId(),
        movement.getMovementType(),
        movement.getQuantityChange(),
        movement.getPreviousQuantity(),
        movement.getNewQuantity(),
        movement.getReason(),
        movement.getCreatedAt());
  }
}
