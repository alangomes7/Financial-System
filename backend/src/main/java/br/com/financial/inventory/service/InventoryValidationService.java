package br.com.financial.inventory.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.InsufficientStockException;
import br.com.financial.inventory.entity.StockMovementType;
import org.springframework.stereotype.Service;

@Service
public class InventoryValidationService {

  public int validateAndCalculateNewQuantity(
      StockMovementType type, int quantityChange, int currentQuantity, String productName) {
    if (type == null) {
      throw new BadRequestException("Movement type is required");
    }
    if (quantityChange == 0) {
      throw new BadRequestException("Quantity change must be non-zero");
    }

    switch (type) {
      case PURCHASE, RETURN, CANCELLATION -> {
        if (quantityChange < 0) {
          throw new BadRequestException(
              "Movement type " + type + " requires a positive quantity change");
        }
      }
      case SALE -> {
        if (quantityChange > 0) {
          throw new BadRequestException("Movement type SALE requires a negative quantity change");
        }
      }
      case ADJUSTMENT -> {
        // Both positive and negative adjustments are permitted as long as resulting stock >= 0.
      }
    }

    int newQuantity = currentQuantity + quantityChange;
    if (newQuantity < 0) {
      throw new InsufficientStockException(
          "Insufficient stock for product '"
              + productName
              + "': available="
              + currentQuantity
              + ", requested deduction="
              + Math.abs(quantityChange));
    }
    return newQuantity;
  }

  public void validateSufficientStock(
      int currentQuantity, int requestedQuantity, String productName) {
    if (requestedQuantity <= 0) {
      throw new BadRequestException("Requested quantity must be greater than zero");
    }
    if (currentQuantity < requestedQuantity) {
      throw new InsufficientStockException(
          "Insufficient stock for product '"
              + productName
              + "': available="
              + currentQuantity
              + ", requested="
              + requestedQuantity);
    }
  }
}
