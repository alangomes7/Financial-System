package br.com.financial.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.InsufficientStockException;
import br.com.financial.inventory.entity.StockMovementType;
import br.com.financial.inventory.service.InventoryValidationService;
import org.junit.jupiter.api.Test;

class InventoryValidationServiceTest {

  private final InventoryValidationService validationService = new InventoryValidationService();

  @Test
  void shouldCalculateValidStockChangesAcrossMovementTypes() {
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.PURCHASE, 5, 10, "Widget"))
        .isEqualTo(15);
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.RETURN, 2, 10, "Widget"))
        .isEqualTo(12);
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.CANCELLATION, 3, 7, "Widget"))
        .isEqualTo(10);
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.SALE, -4, 10, "Widget"))
        .isEqualTo(6);
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.ADJUSTMENT, 3, 10, "Widget"))
        .isEqualTo(13);
    assertThat(
            validationService.validateAndCalculateNewQuantity(
                StockMovementType.ADJUSTMENT, -10, 10, "Widget"))
        .isEqualTo(0);
  }

  @Test
  void shouldRejectNullMovementTypeAndZeroQuantityChange() {
    assertThatThrownBy(
            () -> validationService.validateAndCalculateNewQuantity(null, 5, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);

    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.ADJUSTMENT, 0, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldEnforceSignRulesPerMovementType() {
    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.PURCHASE, -1, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);

    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.RETURN, -1, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);

    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.CANCELLATION, -1, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);

    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.SALE, 1, 10, "Widget"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldRejectDeductionsThatResultInNegativeStock() {
    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.SALE, -11, 10, "Widget"))
        .isInstanceOf(InsufficientStockException.class)
        .hasMessageContaining("Widget");

    assertThatThrownBy(
            () ->
                validationService.validateAndCalculateNewQuantity(
                    StockMovementType.ADJUSTMENT, -11, 10, "Widget"))
        .isInstanceOf(InsufficientStockException.class);
  }

  @Test
  void shouldValidateSufficientStockDirectly() {
    validationService.validateSufficientStock(10, 10, "Widget");

    assertThatThrownBy(() -> validationService.validateSufficientStock(10, 0, "Widget"))
        .isInstanceOf(BadRequestException.class);

    assertThatThrownBy(() -> validationService.validateSufficientStock(5, 6, "Widget"))
        .isInstanceOf(InsufficientStockException.class);
  }
}
