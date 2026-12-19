package br.com.financial.sale.mapper;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.mapper.InstallmentMapper;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.installment.service.FinancialStatusService.SaleFinancialSummary;
import br.com.financial.sale.dto.SaleItemResponse;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleItem;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SaleMapper {

  private final InstallmentMapper installmentMapper;

  public SaleItemResponse toItemResponse(SaleItem item) {
    return new SaleItemResponse(
        item.getId(),
        item.getProductId(),
        item.getProductName(),
        item.getQuantity(),
        item.getUnitPrice(),
        item.getSubtotal());
  }

  public SaleResponse toResponse(
      Sale sale,
      List<SaleItem> items,
      List<Installment> installments,
      List<InstallmentFinancialSummary> installmentSummaries,
      SaleFinancialSummary saleFinancialSummary) {
    List<InstallmentResponse> installmentResponses = new java.util.ArrayList<>(installments.size());
    int totalInstallments = installments.size();
    for (int i = 0; i < installments.size(); i++) {
      installmentResponses.add(
          installmentMapper.toResponse(
              installments.get(i),
              installmentSummaries.get(i),
              sale.getSaleNumber(),
              totalInstallments));
    }
    return new SaleResponse(
        sale.getId(),
        sale.getSaleNumber(),
        sale.getCustomerId(),
        sale.getSaleDate(),
        sale.getTotalAmount(),
        sale.getDiscountAmount(),
        sale.getPaymentDay(),
        saleFinancialSummary.paidAmount(),
        saleFinancialSummary.outstandingBalance(),
        saleFinancialSummary.financialStatus(),
        sale.getNotes(),
        sale.getStatus(),
        sale.getCancelledAt(),
        sale.getCreatedAt(),
        sale.getUpdatedAt(),
        items.stream().map(this::toItemResponse).toList(),
        installmentResponses);
  }
}
