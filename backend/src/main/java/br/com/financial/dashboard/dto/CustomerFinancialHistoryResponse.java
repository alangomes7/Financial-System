package br.com.financial.dashboard.dto;

import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.reconciliation.dto.CustomerCreditResponse;
import br.com.financial.reconciliation.dto.CustomerDebitResponse;
import br.com.financial.reconciliation.dto.PaymentReconciliationAdjustmentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CustomerFinancialHistoryResponse(
    UUID customerId,
    String customerName,
    String customerCpf,
    boolean deleted,
    long confirmedSalesCount,
    long cancelledSalesCount,
    BigDecimal totalSalesAmount,
    BigDecimal totalPaidAmount,
    BigDecimal totalOutstandingBalance,
    long overdueInstallmentsCount,
    BigDecimal overdueAmount,
    List<ReservationResponse> sales,
    List<PaymentResponse> payments,
    BigDecimal totalAvailableCredits,
    BigDecimal totalOutstandingDebits,
    List<CustomerCreditResponse> credits,
    List<CustomerDebitResponse> debits,
    List<PaymentReconciliationAdjustmentResponse> reconciliationAdjustments) {}
