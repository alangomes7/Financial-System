package br.com.financial.payment.service;

import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.payment.dto.CreatePaymentRequest;
import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.dto.PaymentResponse;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.mapper.PaymentMapper;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.TenantAccessGuard;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PaymentService {

  private final PaymentRepository paymentRepository;
  private final InstallmentRepository installmentRepository;
  private final SaleRepository saleRepository;
  private final PaymentMapper paymentMapper;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional
  public PaymentResponse registerPayment(UUID installmentId, CreatePaymentRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Installment installment =
        installmentRepository
            .findByIdAndCompanyIdForUpdate(installmentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    Sale sale =
        saleRepository
            .findByIdAndCompanyId(installment.getSaleId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found"));

    if (sale.getStatus() == SaleStatus.CANCELLED) {
      throw new ConflictException("Cannot register payment for a cancelled sale");
    }
    if (sale.getStatus() != SaleStatus.CONFIRMED) {
      throw new ConflictException("Cannot register payment for an unconfirmed sale");
    }

    BigDecimal confirmedPaid =
        paymentRepository
            .sumConfirmedAmountByCompanyIdAndInstallmentId(companyId, installmentId)
            .setScale(2, RoundingMode.UNNECESSARY);
    BigDecimal outstanding =
        installment.getAmount().subtract(confirmedPaid).setScale(2, RoundingMode.UNNECESSARY);

    if (outstanding.compareTo(BigDecimal.ZERO) <= 0) {
      throw new ConflictException("Installment is already fully paid");
    }

    BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
    if (amount.compareTo(outstanding) > 0) {
      throw new ConflictException(
          "Payment amount exceeds the installment outstanding balance of " + outstanding);
    }

    Payment payment = new Payment();
    payment.setCompanyId(companyId);
    payment.setInstallmentId(installmentId);
    payment.setAmount(amount);
    payment.setPaymentMethod(request.paymentMethod());
    payment.setPaymentDate(
        request.paymentDate() != null ? request.paymentDate() : Instant.now(clock));
    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setTransactionReference(trimToNull(request.transactionReference()));
    payment.setNotes(trimToNull(request.notes()));

    payment = paymentRepository.save(payment);
    return paymentMapper.toResponse(payment);
  }

  @Transactional
  public PaymentResponse cancelPayment(UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(paymentId, PaymentStatus.CANCELLED, request);
  }

  @Transactional
  public PaymentResponse refundPayment(UUID paymentId, PaymentActionRequest request) {
    return transitionPaymentStatus(paymentId, PaymentStatus.REFUNDED, request);
  }

  @Transactional(readOnly = true)
  public PaymentResponse getPayment(UUID paymentId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Payment payment =
        paymentRepository
            .findByIdAndCompanyId(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
    return paymentMapper.toResponse(payment);
  }

  @Transactional(readOnly = true)
  public List<PaymentResponse> listPayments(
      UUID installmentId, UUID saleId, PaymentStatus status, PaymentMethod paymentMethod) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    if (installmentId != null
        && installmentRepository.findByIdAndCompanyId(installmentId, companyId).isEmpty()) {
      throw new ResourceNotFoundException("Installment not found");
    }

    List<UUID> saleInstallmentIds = null;
    if (saleId != null) {
      if (!saleRepository.existsByIdAndCompanyId(saleId, companyId)) {
        throw new ResourceNotFoundException("Sale not found");
      }
      saleInstallmentIds =
          installmentRepository
              .findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId)
              .stream()
              .map(Installment::getId)
              .toList();
      if (saleInstallmentIds.isEmpty()) {
        return List.of();
      }
    }

    final List<UUID> resolvedSaleInstallmentIds = saleInstallmentIds;
    Specification<Payment> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.equal(root.get("companyId"), companyId));
          if (installmentId != null) {
            predicates.add(cb.equal(root.get("installmentId"), installmentId));
          }
          if (resolvedSaleInstallmentIds != null) {
            predicates.add(root.get("installmentId").in(resolvedSaleInstallmentIds));
          }
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (paymentMethod != null) {
            predicates.add(cb.equal(root.get("paymentMethod"), paymentMethod));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Sort sort = Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("createdAt"));
    return paymentRepository.findAll(spec, sort).stream().map(paymentMapper::toResponse).toList();
  }

  private PaymentResponse transitionPaymentStatus(
      UUID paymentId, PaymentStatus targetStatus, PaymentActionRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();

    Payment payment =
        paymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

    installmentRepository
        .findByIdAndCompanyIdForUpdate(payment.getInstallmentId(), companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Installment not found"));

    if (payment.getStatus() != PaymentStatus.CONFIRMED) {
      String verb = targetStatus == PaymentStatus.CANCELLED ? "cancelled" : "refunded";
      throw new ConflictException("Only CONFIRMED payments can be " + verb);
    }

    payment.setStatus(targetStatus);
    if (request != null && StringUtils.hasText(request.notes())) {
      String note = request.notes().trim();
      payment.setNotes(
          StringUtils.hasText(payment.getNotes()) ? payment.getNotes() + "\n" + note : note);
    }

    payment = paymentRepository.save(payment);
    return paymentMapper.toResponse(payment);
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }
}
