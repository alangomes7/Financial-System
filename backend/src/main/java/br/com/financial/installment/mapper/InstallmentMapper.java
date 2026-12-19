package br.com.financial.installment.mapper;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import org.springframework.stereotype.Component;

@Component
public class InstallmentMapper {

  public InstallmentResponse toResponse(
      Installment installment, InstallmentFinancialSummary summary) {
    return toResponse(installment, summary, null, null);
  }

  public InstallmentResponse toResponse(
      Installment installment,
      InstallmentFinancialSummary summary,
      Integer saleNumber,
      Integer totalInstallments) {
    return new InstallmentResponse(
        installment.getId(),
        installment.getSaleId(),
        saleNumber,
        installment.getInstallmentNumber(),
        totalInstallments,
        installment.getAmount(),
        summary.paidAmount(),
        summary.outstandingBalance(),
        summary.status(),
        summary.overdue(),
        installment.getDueDate(),
        installment.getCreatedAt(),
        installment.getUpdatedAt());
  }
}
