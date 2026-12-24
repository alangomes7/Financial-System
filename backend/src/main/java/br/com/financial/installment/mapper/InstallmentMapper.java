package br.com.financial.installment.mapper;

import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.reservation.entity.ReservationInstallment;
import org.springframework.stereotype.Component;

@Component
public class InstallmentMapper {

  public InstallmentResponse toResponse(
      ReservationInstallment installment, InstallmentFinancialSummary summary) {
    return toResponse(installment, summary, null, null);
  }

  public InstallmentResponse toResponse(
      ReservationInstallment installment,
      InstallmentFinancialSummary summary,
      Integer reservationNumber,
      Integer totalInstallments) {
    return new InstallmentResponse(
        installment.getId(),
        installment.getReservationId(),
        reservationNumber,
        installment.getInstallmentNumber(),
        totalInstallments,
        installment.getAmount(),
        summary.paidAmount(),
        summary.outstandingBalance(),
        summary.status(),
        summary.overdue(),
        installment.getDueDate(),
        installment.isManualAmount(),
        installment.getDescription(),
        installment.getCreatedAt(),
        installment.getUpdatedAt());
  }
}
