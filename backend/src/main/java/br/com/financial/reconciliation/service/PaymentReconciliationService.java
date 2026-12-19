package br.com.financial.reconciliation.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.entity.Installment;
import br.com.financial.installment.repository.InstallmentRepository;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.reconciliation.dto.ApplyCustomerCreditRequest;
import br.com.financial.reconciliation.dto.CustomerCreditResponse;
import br.com.financial.reconciliation.dto.CustomerDebitResponse;
import br.com.financial.reconciliation.dto.CustomerReconciliationSummaryResponse;
import br.com.financial.reconciliation.dto.PaymentReconciliationAdjustmentResponse;
import br.com.financial.reconciliation.dto.SettleCustomerDebitRequest;
import br.com.financial.reconciliation.entity.CustomerCredit;
import br.com.financial.reconciliation.entity.CustomerCreditApplication;
import br.com.financial.reconciliation.entity.CustomerCreditStatus;
import br.com.financial.reconciliation.entity.CustomerDebit;
import br.com.financial.reconciliation.entity.CustomerDebitStatus;
import br.com.financial.reconciliation.entity.FinancialSourceType;
import br.com.financial.reconciliation.entity.PaymentReconciliationAdjustment;
import br.com.financial.reconciliation.entity.ReconciliationAdjustmentType;
import br.com.financial.reconciliation.repository.CustomerCreditApplicationRepository;
import br.com.financial.reconciliation.repository.CustomerCreditRepository;
import br.com.financial.reconciliation.repository.CustomerDebitRepository;
import br.com.financial.reconciliation.repository.PaymentReconciliationAdjustmentRepository;
import br.com.financial.reservation.entity.Reservation;
import br.com.financial.reservation.entity.ReservationInstallment;
import br.com.financial.reservation.entity.ReservationPayment;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.repository.ReservationInstallmentRepository;
import br.com.financial.reservation.repository.ReservationPaymentRepository;
import br.com.financial.reservation.repository.ReservationRepository;
import br.com.financial.reservation.service.ReservationCalculationService;
import br.com.financial.reservation.service.ReservationCalculationService.ReservationFinancialSummary;
import br.com.financial.sale.entity.Sale;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.repository.SaleRepository;
import br.com.financial.security.TenantAccessGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PaymentReconciliationService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

  private final InstallmentRepository installmentRepository;
  private final PaymentRepository paymentRepository;
  private final SaleRepository saleRepository;
  private final ReservationRepository reservationRepository;
  private final ReservationInstallmentRepository reservationInstallmentRepository;
  private final ReservationPaymentRepository reservationPaymentRepository;
  private final ReservationCalculationService reservationCalculationService;
  private final CustomerRepository customerRepository;
  private final CustomerCreditRepository customerCreditRepository;
  private final CustomerCreditApplicationRepository customerCreditApplicationRepository;
  private final CustomerDebitRepository customerDebitRepository;
  private final PaymentReconciliationAdjustmentRepository adjustmentRepository;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional
  public void reconcileSale(
      UUID companyId, Sale sale, UUID triggerPaymentId, boolean carryForwardUnderpayment) {
    List<Installment> installments =
        installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
            companyId, sale.getId());
    if (installments.isEmpty()) {
      return;
    }

    List<UUID> installmentIds = installments.stream().map(Installment::getId).toList();
    Map<UUID, BigDecimal> paidByInstallment =
        paymentRepository.findConfirmedPaidTotalsMap(companyId, installmentIds);

    int n = installments.size();
    BigDecimal[] prevAmounts = new BigDecimal[n];
    BigDecimal[] newAmounts = new BigDecimal[n];
    BigDecimal[] paidAmounts = new BigDecimal[n];
    BigDecimal totalPaid = ZERO;

    for (int i = 0; i < n; i++) {
      Installment inst = installments.get(i);
      if (inst.getOriginalAmount() == null) {
        inst.setOriginalAmount(normalize(inst.getAmount()));
      }
      prevAmounts[i] = normalize(inst.getAmount());
      newAmounts[i] = normalize(inst.getOriginalAmount());
      BigDecimal paid = normalize(paidByInstallment.getOrDefault(inst.getId(), ZERO));
      paidAmounts[i] = paid;
      totalPaid = totalPaid.add(paid);
    }

    List<PaymentReconciliationAdjustment> adjustments = new ArrayList<>();

    // Pass 1: Underpayment reconciliation — automatically move shortfall to the final installment
    if (n > 1) {
      int lastIdx = n - 1;
      for (int i = 0; i < lastIdx; i++) {
        boolean underpaid =
            paidAmounts[i].compareTo(ZERO) > 0 && paidAmounts[i].compareTo(newAmounts[i]) < 0;
        if (underpaid) {
          BigDecimal diff = newAmounts[i].subtract(paidAmounts[i]).setScale(2, RoundingMode.HALF_UP);
          newAmounts[i] = paidAmounts[i];
          newAmounts[lastIdx] = newAmounts[lastIdx].add(diff).setScale(2, RoundingMode.HALF_UP);
          if (prevAmounts[i].compareTo(newAmounts[i]) != 0) {
            adjustments.add(
                buildAdjustment(
                    companyId,
                    sale.getCustomerId(),
                    FinancialSourceType.SALE,
                    sale.getId(),
                    triggerPaymentId,
                    installments.get(lastIdx).getId(),
                    ReconciliationAdjustmentType.UNDERPAYMENT_CARRY_FORWARD,
                    diff,
                    "Underpayment from installment "
                        + installments.get(i).getInstallmentNumber()
                        + " carried forward to installment "
                        + installments.get(lastIdx).getInstallmentNumber()));
          }
        }
      }
    }

    // Pass 2: Overpayment reconciliation — deduct excess backward from the final installment
    for (int i = 0; i < n; i++) {
      BigDecimal excess = paidAmounts[i].subtract(newAmounts[i]);
      if (excess.compareTo(ZERO) > 0) {
        for (int j = n - 1; j >= 0 && excess.compareTo(ZERO) > 0; j--) {
          if (j == i) {
            continue;
          }
          BigDecimal available = newAmounts[j].subtract(paidAmounts[j]).max(ZERO);
          BigDecimal reduction = available.min(excess);
          if (reduction.compareTo(ZERO) > 0) {
            newAmounts[j] = newAmounts[j].subtract(reduction).setScale(2, RoundingMode.HALF_UP);
            excess = excess.subtract(reduction).setScale(2, RoundingMode.HALF_UP);
            adjustments.add(
                buildAdjustment(
                    companyId,
                    sale.getCustomerId(),
                    FinancialSourceType.SALE,
                    sale.getId(),
                    triggerPaymentId,
                    installments.get(j).getId(),
                    ReconciliationAdjustmentType.OVERPAYMENT_APPLIED,
                    reduction,
                    "Overpayment from installment "
                        + installments.get(i).getInstallmentNumber()
                        + " applied to installment "
                        + installments.get(j).getInstallmentNumber()));
          }
        }
      }
    }

    boolean changed = false;
    for (int i = 0; i < n; i++) {
      Installment inst = installments.get(i);
      if (normalize(inst.getAmount()).compareTo(newAmounts[i]) != 0) {
        inst.setAmount(newAmounts[i]);
        changed = true;
      }
    }
    if (changed) {
      installmentRepository.saveAll(installments);
    }

    if (!adjustments.isEmpty()) {
      adjustmentRepository.saveAll(adjustments);
    }
  }

  @Transactional
  public void reconcileReservation(
      UUID companyId,
      Reservation reservation,
      UUID triggerPaymentId,
      boolean carryForwardUnderpayment) {
    List<ReservationInstallment> installments =
        reservationInstallmentRepository
            .findAllByCompanyIdAndReservationIdOrderByInstallmentNumberAsc(
                companyId, reservation.getId());

    BigDecimal reservationTotal = normalize(reservation.getTotalAmount());
    BigDecimal totalPaid =
        normalize(
            reservationPaymentRepository.sumConfirmedAmountByCompanyIdAndReservationId(
                companyId, reservation.getId()));
    List<PaymentReconciliationAdjustment> adjustments = new ArrayList<>();

    if (!installments.isEmpty()) {
      List<UUID> installmentIds =
          installments.stream().map(ReservationInstallment::getId).toList();
      Map<UUID, BigDecimal> paidByInstallment =
          new HashMap<>(
              reservationPaymentRepository.findConfirmedPaidTotalsByInstallmentMap(
                  companyId, installmentIds));

      int n = installments.size();
      BigDecimal[] prevAmounts = new BigDecimal[n];
      BigDecimal[] newAmounts = new BigDecimal[n];
      BigDecimal[] paidAmounts = new BigDecimal[n];

      for (int i = 0; i < n; i++) {
        ReservationInstallment inst = installments.get(i);
        if (inst.getOriginalAmount() == null) {
          inst.setOriginalAmount(normalize(inst.getAmount()));
        }
        prevAmounts[i] = normalize(inst.getAmount());
        newAmounts[i] = normalize(inst.getOriginalAmount());
        paidAmounts[i] = normalize(paidByInstallment.getOrDefault(inst.getId(), ZERO));
      }

      // Pass 1: Underpayment reconciliation — automatically move shortfall to the final installment
      if (n > 1) {
        int lastIdx = n - 1;
        for (int i = 0; i < lastIdx; i++) {
          boolean underpaid =
              paidAmounts[i].compareTo(ZERO) > 0 && paidAmounts[i].compareTo(newAmounts[i]) < 0;
          if (underpaid) {
            BigDecimal diff =
                newAmounts[i].subtract(paidAmounts[i]).setScale(2, RoundingMode.HALF_UP);
            newAmounts[i] = paidAmounts[i];
            newAmounts[lastIdx] = newAmounts[lastIdx].add(diff).setScale(2, RoundingMode.HALF_UP);
            if (prevAmounts[i].compareTo(newAmounts[i]) != 0) {
              adjustments.add(
                  buildAdjustment(
                      companyId,
                      reservation.getCustomerId(),
                      FinancialSourceType.RESERVATION,
                      reservation.getId(),
                      triggerPaymentId,
                      installments.get(lastIdx).getId(),
                      ReconciliationAdjustmentType.UNDERPAYMENT_CARRY_FORWARD,
                      diff,
                      "Underpayment from reservation installment "
                          + installments.get(i).getInstallmentNumber()
                          + " carried forward to installment "
                          + installments.get(lastIdx).getInstallmentNumber()));
            }
          }
        }
      }

      // Pass 2: Overpayment reconciliation — deduct excess backward from the final installment
      for (int i = 0; i < n; i++) {
        BigDecimal excess = paidAmounts[i].subtract(newAmounts[i]);
        if (excess.compareTo(ZERO) > 0) {
          for (int j = n - 1; j >= 0 && excess.compareTo(ZERO) > 0; j--) {
            if (j == i) {
              continue;
            }
            BigDecimal available = newAmounts[j].subtract(paidAmounts[j]).max(ZERO);
            BigDecimal reduction = available.min(excess);
            if (reduction.compareTo(ZERO) > 0) {
              newAmounts[j] = newAmounts[j].subtract(reduction).setScale(2, RoundingMode.HALF_UP);
              excess = excess.subtract(reduction).setScale(2, RoundingMode.HALF_UP);
              adjustments.add(
                  buildAdjustment(
                      companyId,
                      reservation.getCustomerId(),
                      FinancialSourceType.RESERVATION,
                      reservation.getId(),
                      triggerPaymentId,
                      installments.get(j).getId(),
                      ReconciliationAdjustmentType.OVERPAYMENT_APPLIED,
                      reduction,
                      "Overpayment from reservation installment "
                          + installments.get(i).getInstallmentNumber()
                          + " applied to installment "
                          + installments.get(j).getInstallmentNumber()));
            }
          }
        }
      }

      boolean changed = false;
      for (int i = 0; i < n; i++) {
        ReservationInstallment inst = installments.get(i);
        if (normalize(inst.getAmount()).compareTo(newAmounts[i]) != 0) {
          inst.setAmount(newAmounts[i]);
          changed = true;
        }
      }
      if (changed) {
        reservationInstallmentRepository.saveAll(installments);
      }
    }

    if (!adjustments.isEmpty()) {
      adjustmentRepository.saveAll(adjustments);
    }

    int confirmedCount =
        (int)
            reservationPaymentRepository
                .findAllByCompanyIdAndReservationIdOrderByPaymentDateDescCreatedAtDesc(
                    companyId, reservation.getId())
                .stream()
                .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
                .count();
    ReservationFinancialSummary summary =
        reservationCalculationService.calculate(
            reservation.getStatus(), reservationTotal, totalPaid, confirmedCount);
    if (reservation.getStatus() != summary.derivedStatus()) {
      reservation.setStatus(summary.derivedStatus());
      reservationRepository.save(reservation);
    }
  }

  @Transactional
  public CustomerCreditResponse applyCredit(UUID creditId, ApplyCustomerCreditRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CustomerCredit credit =
        customerCreditRepository
            .findByIdAndCompanyIdForUpdate(creditId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer credit not found"));

    if (credit.getStatus() == CustomerCreditStatus.REVERSED
        || credit.getStatus() == CustomerCreditStatus.CONSUMED) {
      throw new ConflictException("Customer credit is not available to apply");
    }

    BigDecimal applyAmount = normalize(request.amount());
    if (applyAmount.compareTo(ZERO) <= 0) {
      throw new BadRequestException("Applied amount must be greater than zero");
    }
    if (applyAmount.compareTo(normalize(credit.getAvailableAmount())) > 0) {
      throw new ConflictException(
          "Applied amount exceeds available credit balance of " + credit.getAvailableAmount());
    }

    String note =
        StringUtils.hasText(request.notes())
            ? request.notes().trim()
            : "Applied from customer credit " + credit.getId();

    UUID createdPaymentId;
    UUID resolvedInstallmentId = request.targetInstallmentId();

    if (request.targetType() == FinancialSourceType.SALE) {
      Sale sale =
          saleRepository
              .findByIdAndCompanyId(request.targetId(), companyId)
              .orElseThrow(() -> new ResourceNotFoundException("Target sale not found"));
      if (!sale.getCustomerId().equals(credit.getCustomerId())) {
        throw new ConflictException("Customer credit belongs to a different customer");
      }
      if (sale.getStatus() != SaleStatus.CONFIRMED) {
        throw new ConflictException("Cannot apply credit to an unconfirmed or cancelled sale");
      }

      List<Installment> installments =
          installmentRepository.findAllByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(
              companyId, sale.getId());
      if (installments.isEmpty()) {
        throw new ConflictException("Target sale has no installments");
      }

      Installment targetInst;
      if (resolvedInstallmentId != null) {
        targetInst =
            installmentRepository
                .findByIdAndCompanyIdForUpdate(resolvedInstallmentId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Target installment not found"));
        if (!targetInst.getSaleId().equals(sale.getId())) {
          throw new BadRequestException("Installment does not belong to the target sale");
        }
      } else {
        Map<UUID, BigDecimal> paidMap =
            paymentRepository.findConfirmedPaidTotalsMap(
                companyId, installments.stream().map(Installment::getId).toList());
        targetInst =
            installments.stream()
                .filter(
                    inst ->
                        normalize(inst.getAmount())
                                .subtract(normalize(paidMap.getOrDefault(inst.getId(), ZERO)))
                                .compareTo(ZERO)
                            > 0)
                .findFirst()
                .orElse(installments.getLast());
        resolvedInstallmentId = targetInst.getId();
      }

      Payment payment = new Payment();
      payment.setCompanyId(companyId);
      payment.setInstallmentId(targetInst.getId());
      payment.setAmount(applyAmount);
      payment.setPaymentMethod(PaymentMethod.OTHER);
      payment.setPaymentDate(Instant.now(clock));
      payment.setStatus(PaymentStatus.CONFIRMED);
      payment.setTransactionReference("CREDIT:" + credit.getId());
      payment.setNotes(note);
      payment = paymentRepository.saveAndFlush(payment);
      createdPaymentId = payment.getId();

      reconcileSale(companyId, sale, createdPaymentId, false);
    } else {
      Reservation reservation =
          reservationRepository
              .findByIdAndCompanyIdForUpdate(request.targetId(), companyId)
              .orElseThrow(() -> new ResourceNotFoundException("Target reservation not found"));
      if (!reservation.getCustomerId().equals(credit.getCustomerId())) {
        throw new ConflictException("Customer credit belongs to a different customer");
      }
      if (reservation.getStatus() == ReservationStatus.CANCELLED
          || reservation.getStatus() == ReservationStatus.DELIVERED) {
        throw new ConflictException(
            "Cannot apply credit to a delivered or cancelled reservation");
      }

      if (resolvedInstallmentId != null) {
        reservationInstallmentRepository
            .findByIdAndCompanyIdAndReservationIdForUpdate(
                resolvedInstallmentId, companyId, reservation.getId())
            .orElseThrow(
                () -> new ResourceNotFoundException("Target reservation installment not found"));
      }

      ReservationPayment payment = new ReservationPayment();
      payment.setCompanyId(companyId);
      payment.setReservationId(reservation.getId());
      payment.setReservationInstallmentId(resolvedInstallmentId);
      payment.setAmount(applyAmount);
      payment.setPaymentMethod(PaymentMethod.OTHER);
      payment.setPaymentDate(Instant.now(clock));
      payment.setStatus(PaymentStatus.CONFIRMED);
      payment.setTransactionReference("CREDIT:" + credit.getId());
      payment.setNotes(note);
      payment = reservationPaymentRepository.saveAndFlush(payment);
      createdPaymentId = payment.getId();

      reconcileReservation(companyId, reservation, createdPaymentId, false);
    }

    BigDecimal newConsumed = normalize(credit.getConsumedAmount()).add(applyAmount);
    BigDecimal newAvailable = normalize(credit.getOriginalAmount()).subtract(newConsumed).max(ZERO);
    credit.setConsumedAmount(newConsumed);
    credit.setAvailableAmount(newAvailable);
    credit.setStatus(
        newAvailable.compareTo(ZERO) == 0
            ? CustomerCreditStatus.CONSUMED
            : CustomerCreditStatus.PARTIALLY_CONSUMED);
    credit = customerCreditRepository.save(credit);

    CustomerCreditApplication application = new CustomerCreditApplication();
    application.setCompanyId(companyId);
    application.setCreditId(credit.getId());
    application.setTargetType(request.targetType());
    application.setTargetId(request.targetId());
    application.setTargetInstallmentId(resolvedInstallmentId);
    application.setAmount(applyAmount);
    application.setAppliedAt(Instant.now(clock));
    customerCreditApplicationRepository.save(application);

    adjustmentRepository.save(
        buildAdjustment(
            companyId,
            credit.getCustomerId(),
            request.targetType(),
            request.targetId(),
            createdPaymentId,
            resolvedInstallmentId,
            ReconciliationAdjustmentType.CREDIT_APPLIED,
            applyAmount,
            "Applied customer credit from " + credit.getSourceType() + " " + credit.getSourceId()));

    return toCreditResponse(credit);
  }

  @Transactional
  public CustomerDebitResponse settleDebit(UUID debitId, SettleCustomerDebitRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CustomerDebit debit =
        customerDebitRepository
            .findByIdAndCompanyIdForUpdate(debitId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer debit not found"));

    if (debit.getStatus() == CustomerDebitStatus.REVERSED
        || debit.getStatus() == CustomerDebitStatus.SETTLED) {
      throw new ConflictException("Customer debit is already settled or reversed");
    }

    BigDecimal payAmount = normalize(request.amount());
    if (payAmount.compareTo(ZERO) <= 0) {
      throw new BadRequestException("Settlement amount must be greater than zero");
    }
    if (payAmount.compareTo(normalize(debit.getRemainingBalance())) > 0) {
      throw new ConflictException(
          "Settlement amount exceeds remaining debit balance of " + debit.getRemainingBalance());
    }

    BigDecimal newPaid = normalize(debit.getPaidAmount()).add(payAmount);
    BigDecimal newRemaining = normalize(debit.getOriginalAmount()).subtract(newPaid).max(ZERO);
    debit.setPaidAmount(newPaid);
    debit.setRemainingBalance(newRemaining);
    debit.setStatus(
        newRemaining.compareTo(ZERO) == 0
            ? CustomerDebitStatus.SETTLED
            : CustomerDebitStatus.PARTIALLY_PAID);
    if (StringUtils.hasText(request.notes())) {
      String note = request.notes().trim();
      debit.setNotes(
          StringUtils.hasText(debit.getNotes()) ? debit.getNotes() + "\n" + note : note);
    }
    debit = customerDebitRepository.save(debit);

    adjustmentRepository.save(
        buildAdjustment(
            companyId,
            debit.getCustomerId(),
            debit.getSourceType(),
            debit.getSourceId(),
            null,
            null,
            ReconciliationAdjustmentType.DEBIT_SETTLED,
            payAmount,
            StringUtils.hasText(request.notes())
                ? request.notes().trim()
                : "Debit settlement registered"));

    return toDebitResponse(debit);
  }

  @Transactional(readOnly = true)
  public CustomerReconciliationSummaryResponse getCustomerSummary(UUID customerId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    customerRepository
        .findByIdAndCompanyId(customerId, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    return buildCustomerSummary(companyId, customerId);
  }

  @Transactional(readOnly = true)
  public CustomerReconciliationSummaryResponse buildCustomerSummary(
      UUID companyId, UUID customerId) {
    List<CustomerCredit> credits =
        customerCreditRepository.findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
            companyId, customerId);
    List<CustomerDebit> debits =
        customerDebitRepository.findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
            companyId, customerId);
    List<PaymentReconciliationAdjustment> adjustments =
        adjustmentRepository.findAllByCompanyIdAndCustomerIdOrderByCreatedAtDesc(
            companyId, customerId);

    BigDecimal totalAvailableCredits =
        credits.stream()
            .filter(
                c ->
                    c.getStatus() == CustomerCreditStatus.AVAILABLE
                        || c.getStatus() == CustomerCreditStatus.PARTIALLY_CONSUMED)
            .map(c -> normalize(c.getAvailableAmount()))
            .reduce(ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

    BigDecimal totalOutstandingDebits =
        debits.stream()
            .filter(
                d ->
                    d.getStatus() == CustomerDebitStatus.OPEN
                        || d.getStatus() == CustomerDebitStatus.PARTIALLY_PAID)
            .map(d -> normalize(d.getRemainingBalance()))
            .reduce(ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

    return new CustomerReconciliationSummaryResponse(
        customerId,
        totalAvailableCredits,
        totalOutstandingDebits,
        credits.stream().map(this::toCreditResponse).toList(),
        debits.stream().map(this::toDebitResponse).toList(),
        adjustments.stream().map(this::toAdjustmentResponse).toList());
  }

  private void reconcileCreditAndDebit(
      UUID companyId,
      UUID customerId,
      FinancialSourceType sourceType,
      UUID sourceId,
      UUID triggerPaymentId,
      BigDecimal transactionTotal,
      BigDecimal totalPaid,
      boolean finalInstallmentUnderpaid,
      List<PaymentReconciliationAdjustment> adjustments) {
    Optional<CustomerCredit> existingCreditOpt =
        customerCreditRepository.findByCompanyIdAndSourceTypeAndSourceId(
            companyId, sourceType, sourceId);
    Optional<CustomerDebit> existingDebitOpt =
        customerDebitRepository.findByCompanyIdAndSourceTypeAndSourceId(
            companyId, sourceType, sourceId);

    BigDecimal excess = totalPaid.subtract(transactionTotal).setScale(2, RoundingMode.HALF_UP);
    if (excess.compareTo(ZERO) > 0) {
      // Upsert CustomerCredit
      if (existingCreditOpt.isPresent()) {
        CustomerCredit credit = existingCreditOpt.get();
        BigDecimal consumed = normalize(credit.getConsumedAmount());
        if (consumed.compareTo(excess) > 0) {
          throw new ConflictException(
              "Cannot reduce payment because generated customer credit has already been consumed ("
                  + consumed
                  + ")");
        }
        BigDecimal prevOriginal = normalize(credit.getOriginalAmount());
        CustomerCreditStatus prevStatus = credit.getStatus();
        credit.setOriginalAmount(excess);
        credit.setAvailableAmount(excess.subtract(consumed).setScale(2, RoundingMode.HALF_UP));
        credit.setStatus(resolveCreditStatus(consumed, credit.getAvailableAmount()));
        customerCreditRepository.save(credit);
        if (prevOriginal.compareTo(excess) != 0 || prevStatus == CustomerCreditStatus.REVERSED) {
          adjustments.add(
              buildAdjustment(
                  companyId,
                  customerId,
                  sourceType,
                  sourceId,
                  triggerPaymentId,
                  null,
                  ReconciliationAdjustmentType.CREDIT_UPDATED,
                  excess,
                  "Customer credit updated due to overpayment on " + sourceType));
        }
      } else {
        CustomerCredit credit = new CustomerCredit();
        credit.setCompanyId(companyId);
        credit.setCustomerId(customerId);
        credit.setSourceType(sourceType);
        credit.setSourceId(sourceId);
        credit.setOriginalAmount(excess);
        credit.setAvailableAmount(excess);
        credit.setConsumedAmount(ZERO);
        credit.setStatus(CustomerCreditStatus.AVAILABLE);
        credit.setNotes("Generated from overpayment on " + sourceType);
        customerCreditRepository.save(credit);
        adjustments.add(
            buildAdjustment(
                companyId,
                customerId,
                sourceType,
                sourceId,
                triggerPaymentId,
                null,
                ReconciliationAdjustmentType.CREDIT_GENERATED,
                excess,
                "Customer credit generated from overpayment on " + sourceType));
      }

      // Reverse any existing open debit
      reverseDebitIfPresent(
          existingDebitOpt, companyId, customerId, sourceType, sourceId, triggerPaymentId, adjustments);
      return;
    }

    // No overpayment -> reverse any existing credit if unconsumed
    if (existingCreditOpt.isPresent()) {
      CustomerCredit credit = existingCreditOpt.get();
      if (credit.getStatus() != CustomerCreditStatus.REVERSED) {
        BigDecimal consumed = normalize(credit.getConsumedAmount());
        if (consumed.compareTo(ZERO) > 0) {
          throw new ConflictException(
              "Cannot reverse or reduce payment because generated customer credit has already been consumed ("
                  + consumed
                  + ")");
        }
        BigDecimal reversedAmount = normalize(credit.getOriginalAmount());
        credit.setOriginalAmount(ZERO);
        credit.setAvailableAmount(ZERO);
        credit.setStatus(CustomerCreditStatus.REVERSED);
        customerCreditRepository.save(credit);
        adjustments.add(
            buildAdjustment(
                companyId,
                customerId,
                sourceType,
                sourceId,
                triggerPaymentId,
                null,
                ReconciliationAdjustmentType.CREDIT_REVERSED,
                reversedAmount,
                "Customer credit reversed after payment adjustment on " + sourceType));
      }
    }

    // Handle debit when final installment is underpaid and cannot be absorbed
    BigDecimal shortfall = transactionTotal.subtract(totalPaid).setScale(2, RoundingMode.HALF_UP);
    if (shortfall.compareTo(ZERO) > 0 && finalInstallmentUnderpaid) {
      if (existingDebitOpt.isPresent()) {
        CustomerDebit debit = existingDebitOpt.get();
        BigDecimal paid = normalize(debit.getPaidAmount());
        BigDecimal prevOriginal = normalize(debit.getOriginalAmount());
        CustomerDebitStatus prevStatus = debit.getStatus();
        debit.setOriginalAmount(shortfall);
        debit.setRemainingBalance(shortfall.subtract(paid).max(ZERO).setScale(2, RoundingMode.HALF_UP));
        debit.setStatus(
            debit.getRemainingBalance().compareTo(ZERO) == 0
                ? CustomerDebitStatus.SETTLED
                : (paid.compareTo(ZERO) > 0
                    ? CustomerDebitStatus.PARTIALLY_PAID
                    : CustomerDebitStatus.OPEN));
        customerDebitRepository.save(debit);
        if (prevOriginal.compareTo(shortfall) != 0 || prevStatus == CustomerDebitStatus.REVERSED) {
          adjustments.add(
              buildAdjustment(
                  companyId,
                  customerId,
                  sourceType,
                  sourceId,
                  triggerPaymentId,
                  null,
                  ReconciliationAdjustmentType.DEBIT_UPDATED,
                  shortfall,
                  "Outstanding debit updated due to underpayment on " + sourceType));
        }
      } else {
        CustomerDebit debit = new CustomerDebit();
        debit.setCompanyId(companyId);
        debit.setCustomerId(customerId);
        debit.setSourceType(sourceType);
        debit.setSourceId(sourceId);
        debit.setOriginalAmount(shortfall);
        debit.setPaidAmount(ZERO);
        debit.setRemainingBalance(shortfall);
        debit.setStatus(CustomerDebitStatus.OPEN);
        debit.setNotes("Generated from underpayment on final installment of " + sourceType);
        customerDebitRepository.save(debit);
        adjustments.add(
            buildAdjustment(
                companyId,
                customerId,
                sourceType,
                sourceId,
                triggerPaymentId,
                null,
                ReconciliationAdjustmentType.DEBIT_GENERATED,
                shortfall,
                "Outstanding debit generated from underpayment on " + sourceType));
      }
    } else {
      reverseDebitIfPresent(
          existingDebitOpt, companyId, customerId, sourceType, sourceId, triggerPaymentId, adjustments);
    }
  }

  private void reverseDebitIfPresent(
      Optional<CustomerDebit> existingDebitOpt,
      UUID companyId,
      UUID customerId,
      FinancialSourceType sourceType,
      UUID sourceId,
      UUID triggerPaymentId,
      List<PaymentReconciliationAdjustment> adjustments) {
    if (existingDebitOpt.isEmpty()) {
      return;
    }
    CustomerDebit debit = existingDebitOpt.get();
    if (debit.getStatus() == CustomerDebitStatus.REVERSED
        || debit.getStatus() == CustomerDebitStatus.SETTLED) {
      return;
    }
    BigDecimal remaining = normalize(debit.getRemainingBalance());
    debit.setRemainingBalance(ZERO);
    debit.setStatus(
        normalize(debit.getPaidAmount()).compareTo(ZERO) > 0
            ? CustomerDebitStatus.SETTLED
            : CustomerDebitStatus.REVERSED);
    customerDebitRepository.save(debit);
    adjustments.add(
        buildAdjustment(
            companyId,
            customerId,
            sourceType,
            sourceId,
            triggerPaymentId,
            null,
            ReconciliationAdjustmentType.DEBIT_REVERSED,
            remaining,
            "Outstanding debit resolved/reversed after payment adjustment on " + sourceType));
  }

  private static CustomerCreditStatus resolveCreditStatus(
      BigDecimal consumed, BigDecimal available) {
    if (available.compareTo(ZERO) == 0) {
      return CustomerCreditStatus.CONSUMED;
    }
    return consumed.compareTo(ZERO) > 0
        ? CustomerCreditStatus.PARTIALLY_CONSUMED
        : CustomerCreditStatus.AVAILABLE;
  }

  private PaymentReconciliationAdjustment buildAdjustment(
      UUID companyId,
      UUID customerId,
      FinancialSourceType sourceType,
      UUID sourceId,
      UUID paymentId,
      UUID installmentId,
      ReconciliationAdjustmentType type,
      BigDecimal amount,
      String description) {
    PaymentReconciliationAdjustment adj = new PaymentReconciliationAdjustment();
    adj.setCompanyId(companyId);
    adj.setCustomerId(customerId);
    adj.setSourceType(sourceType);
    adj.setSourceId(sourceId);
    adj.setPaymentId(paymentId);
    adj.setInstallmentId(installmentId);
    adj.setAdjustmentType(type);
    adj.setAmount(normalize(amount));
    adj.setDescription(description);
    adj.setCreatedAt(Instant.now(clock));
    return adj;
  }

  private CustomerCreditResponse toCreditResponse(CustomerCredit c) {
    return new CustomerCreditResponse(
        c.getId(),
        c.getCustomerId(),
        c.getSourceType(),
        c.getSourceId(),
        normalize(c.getOriginalAmount()),
        normalize(c.getAvailableAmount()),
        normalize(c.getConsumedAmount()),
        c.getStatus(),
        c.getNotes(),
        c.getCreatedAt(),
        c.getUpdatedAt());
  }

  private CustomerDebitResponse toDebitResponse(CustomerDebit d) {
    return new CustomerDebitResponse(
        d.getId(),
        d.getCustomerId(),
        d.getSourceType(),
        d.getSourceId(),
        normalize(d.getOriginalAmount()),
        normalize(d.getPaidAmount()),
        normalize(d.getRemainingBalance()),
        d.getStatus(),
        d.getNotes(),
        d.getCreatedAt(),
        d.getUpdatedAt());
  }

  private PaymentReconciliationAdjustmentResponse toAdjustmentResponse(
      PaymentReconciliationAdjustment a) {
    return new PaymentReconciliationAdjustmentResponse(
        a.getId(),
        a.getCustomerId(),
        a.getSourceType(),
        a.getSourceId(),
        a.getPaymentId(),
        a.getInstallmentId(),
        a.getAdjustmentType(),
        normalize(a.getAmount()),
        a.getDescription(),
        a.getCreatedAt());
  }

  private static BigDecimal normalize(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
