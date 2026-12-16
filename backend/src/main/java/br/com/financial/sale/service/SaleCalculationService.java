package br.com.financial.sale.service;

import br.com.financial.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SaleCalculationService {

  public BigDecimal calculateSubtotal(int quantity, BigDecimal unitPrice) {
    if (quantity <= 0) {
      throw new BadRequestException("Quantity must be greater than zero");
    }
    if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Unit price must be non-negative");
    }
    return unitPrice
        .setScale(2, RoundingMode.UNNECESSARY)
        .multiply(BigDecimal.valueOf(quantity))
        .setScale(2, RoundingMode.UNNECESSARY);
  }

  public BigDecimal calculateTotal(List<BigDecimal> subtotals, BigDecimal discountAmount) {
    if (subtotals == null || subtotals.isEmpty()) {
      throw new BadRequestException("A sale must contain at least one item");
    }
    BigDecimal itemsTotal =
        subtotals.stream()
            .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY), BigDecimal::add);

    BigDecimal normalizedDiscount =
        discountAmount == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)
            : discountAmount.setScale(2, RoundingMode.UNNECESSARY);

    if (normalizedDiscount.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Discount amount cannot be negative");
    }

    BigDecimal total = itemsTotal.subtract(normalizedDiscount);
    if (total.compareTo(BigDecimal.ZERO) < 0) {
      throw new BadRequestException("Discount amount cannot exceed items subtotal");
    }
    return total.setScale(2, RoundingMode.UNNECESSARY);
  }
}
