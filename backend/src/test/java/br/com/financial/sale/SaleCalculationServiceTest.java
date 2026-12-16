package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.sale.service.SaleCalculationService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SaleCalculationServiceTest {

  private final SaleCalculationService service = new SaleCalculationService();

  @Test
  void shouldCalculateSubtotalsAndTotalWithDiscount() {
    BigDecimal sub1 = service.calculateSubtotal(3, new BigDecimal("19.90"));
    BigDecimal sub2 = service.calculateSubtotal(2, new BigDecimal("50"));

    assertThat(sub1).isEqualByComparingTo("59.70");
    assertThat(sub2).isEqualByComparingTo("100.00");

    BigDecimal total = service.calculateTotal(List.of(sub1, sub2), new BigDecimal("9.70"));
    assertThat(total).isEqualByComparingTo("150.00");
  }

  @Test
  void shouldAllowFullDiscountDownToZero() {
    BigDecimal total =
        service.calculateTotal(List.of(new BigDecimal("40.00")), new BigDecimal("40.00"));
    assertThat(total).isEqualByComparingTo("0.00");
  }

  @Test
  void shouldRejectInvalidQuantitiesPricesAndDiscounts() {
    assertThatThrownBy(() -> service.calculateSubtotal(0, new BigDecimal("10.00")))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.calculateSubtotal(1, new BigDecimal("-0.01")))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.calculateTotal(List.of(), BigDecimal.ZERO))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.calculateTotal(List.of(new BigDecimal("10.00")), new BigDecimal("-1.00")))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.calculateTotal(List.of(new BigDecimal("10.00")), new BigDecimal("10.01")))
        .isInstanceOf(BadRequestException.class);
  }
}
