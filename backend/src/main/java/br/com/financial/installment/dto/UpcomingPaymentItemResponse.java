package br.com.financial.installment.dto;

import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.installment.entity.UpcomingPaymentStatus;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record UpcomingPaymentItemResponse(
    UUID installmentId,
    UUID saleId,
    Integer saleNumber,
    String saleName,
    ReservationStatus saleStatus,
    ReservationOrigin saleOrigin,
    UUID customerId,
    String customerName,
    String customerWhatsapp,
    Integer installmentNumber,
    Integer totalInstallments,
    LocalDate dueDate,
    BigDecimal originalAmount,
    BigDecimal amount,
    BigDecimal paidAmount,
    BigDecimal outstandingBalance,
    InstallmentStatus installmentStatus,
    UpcomingPaymentStatus paymentStatus,
    boolean overdue,
    boolean dueToday,
    boolean partiallyPaid,
    long daysOverdue) {}
