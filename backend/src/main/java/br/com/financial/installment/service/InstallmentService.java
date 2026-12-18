package br.com.financial.installment.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.dto.UpdateInstallmentDueDateRequest;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.mapper.InstallmentMapper;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.installment.service.FinancialStatusService.InstallmentFinancialSummary;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InstallmentService {

  private final InstallmentRepository installmentRepository;
  private final SaleRepository saleRepository;
  private final PaymentRepository paymentRepository;
  private final FinancialStatusService financialStatusService;
  private final InstallmentMapper installmentMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public List<InstallmentResponse> listInstallments(
      UUID saleId, InstallmentStatus status, Boolean overdueOnly) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    List<Installment> installments;
    if (saleId != null) {
      if (!saleRepository.existsByIdAndCompanyId(saleId, companyId)) {
        throw new ResourceNotFoundException("Sale not found");
      }
      installments =
          installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
              companyId, saleId);
    } else {
      installments =
          installmentRepository.findAllByCompanyIdOrderByDueDateAscInstallmentNumberAsc(companyId);
    }

    if (installments.isEmpty()) {
      return List.of();
    }

    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidTotals =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);
    LocalDate today = LocalDate.now(clock);

    return installments.stream()
        .map(
            installment -> {
              InstallmentFinancialSummary summary =
                  financialStatusService.calculateInstallmentStatus(
                      installment.getAmount(),
                      paidTotals.getOrDefault(installment.getId(), BigDecimal.ZERO),
                      installment.getDueDate(),
                      today);
              return installmentMapper.toResponse(installment, summary);
            })
        .filter(response -> status == null || response.status() == status)
        .filter(response -> !Boolean.TRUE.equals(overdueOnly) || response.overdue())
        .toList();
  }

  @Transactional(readOnly = true)
  public InstallmentResponse getInstallment(UUID id) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Installment installment =
        installmentRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    BigDecimal paid =
        paymentRepository.sumConfirmedAmountByCompanyIdAndInstallmentId(companyId, id);
    InstallmentFinancialSummary summary =
        financialStatusService.calculateInstallmentStatus(
            installment.getAmount(), paid, installment.getDueDate(), LocalDate.now(clock));
    return installmentMapper.toResponse(installment, summary);
  }

  @Transactional
  public InstallmentResponse updateInstallmentDueDate(
      UUID id, UpdateInstallmentDueDateRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Installment installment =
        installmentRepository
            .findByIdAndCompanyIdForUpdate(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    Sale sale =
        saleRepository
            .findByIdAndCompanyId(installment.getSaleId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    if (sale.getStatus() == SaleStatus.CANCELLED) {
      throw new ConflictException("Cancelled sales cannot have installment due dates modified");
    }

    installment.setDueDate(request.dueDate());
    installment = installmentRepository.save(installment);

    BigDecimal paid =
        paymentRepository.sumConfirmedAmountByCompanyIdAndInstallmentId(companyId, id);
    InstallmentFinancialSummary summary =
        financialStatusService.calculateInstallmentStatus(
            installment.getAmount(), paid, installment.getDueDate(), LocalDate.now(clock));
    return installmentMapper.toResponse(installment, summary);
  }
}
