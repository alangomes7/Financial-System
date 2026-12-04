package br.com.financial.payment;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.expense.AccountPayableModel;
import br.com.financial.expense.AccountPayableRepository;
import br.com.financial.expense.PayableStatus;
import br.com.financial.sale.AccountReceivableModel;
import br.com.financial.sale.AccountReceivableRepository;
import br.com.financial.sale.PaymentAllocationModel;
import br.com.financial.sale.PaymentAllocationRepository;
import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentModel;
import br.com.financial.sale.PaymentRepository;
import br.com.financial.sale.PaymentStatus;
import br.com.financial.sale.ReceivableStatus;
import br.com.financial.sale.SaleModel;
import br.com.financial.sale.SaleRepository;
import br.com.financial.sale.SaleStatus;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

  private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final String CASH_FLOW_FORMULA =
      "Net cash movement = posted receipts - posted disbursements (including refunds; "
          + "excluding reversed payments and reversal compensations). Net cash movement is not profit.";

  private final PaymentRepository paymentRepository;
  private final PaymentAllocationRepository allocationRepository;
  private final CashAccountRepository cashAccountRepository;
  private final AccountReceivableRepository receivableRepository;
  private final AccountPayableRepository payableRepository;
  private final SaleRepository saleRepository;
  private final AuditService auditService;
  private final Clock clock;

  @Autowired
  public PaymentService(
      PaymentRepository paymentRepository,
      PaymentAllocationRepository allocationRepository,
      CashAccountRepository cashAccountRepository,
      AccountReceivableRepository receivableRepository,
      AccountPayableRepository payableRepository,
      SaleRepository saleRepository,
      AuditService auditService) {
    this(
        paymentRepository,
        allocationRepository,
        cashAccountRepository,
        receivableRepository,
        payableRepository,
        saleRepository,
        auditService,
        Clock.system(BUSINESS_ZONE));
  }

  PaymentService(
      PaymentRepository paymentRepository,
      PaymentAllocationRepository allocationRepository,
      CashAccountRepository cashAccountRepository,
      AccountReceivableRepository receivableRepository,
      AccountPayableRepository payableRepository,
      SaleRepository saleRepository,
      AuditService auditService,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.allocationRepository = allocationRepository;
    this.cashAccountRepository = cashAccountRepository;
    this.receivableRepository = receivableRepository;
    this.payableRepository = payableRepository;
    this.saleRepository = saleRepository;
    this.auditService = auditService;
    this.clock = clock;
  }

  // ---------------------------------------------------------------------------
  // Cash Accounts (Payment Channels)
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<CashAccountResponse> getCashAccounts(UUID companyId, Boolean active) {
    List<CashAccountModel> accounts =
        active == null
            ? cashAccountRepository.findAllByCompanyIdOrderByNameAsc(companyId)
            : cashAccountRepository.findByCompanyIdAndActiveOrderByNameAsc(companyId, active);
    return accounts.stream().map(CashAccountResponse::from).toList();
  }

  @Transactional
  public CashAccountResponse createCashAccount(
      UUID companyId, CashAccountRequest request, UUID actorId) {
    String normalizedName = request.name().trim();
    cashAccountRepository
        .findByCompanyIdAndNameIgnoreCase(companyId, normalizedName)
        .ifPresent(
            existing -> {
              throw new BusinessRuleException(
                  "A cash account with this name already exists: " + normalizedName);
            });

    CashAccountModel model = new CashAccountModel();
    model.setCompanyId(companyId);
    model.setName(normalizedName);
    model.setChannelType(request.channelType());
    model.setBankName(trimToNull(request.bankName()));
    model.setBranchNumber(trimToNull(request.branchNumber()));
    model.setAccountNumber(trimToNull(request.accountNumber()));
    model.setPixKey(trimToNull(request.pixKey()));
    model.setOpeningBalance(
        request.openingBalance() != null ? money(request.openingBalance()) : ZERO);
    model.setActive(true);
    model.setCreatedBy(actorId);
    model.setUpdatedBy(actorId);

    CashAccountModel saved = cashAccountRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CASH_ACCOUNT_CREATED,
        "CASH_ACCOUNT",
        saved.getId());
    return CashAccountResponse.from(saved);
  }

  @Transactional
  public CashAccountResponse updateCashAccount(
      UUID companyId, UUID id, CashAccountRequest request, UUID actorId) {
    CashAccountModel model =
        cashAccountRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Cash account not found: " + id));

    String normalizedName = request.name().trim();
    cashAccountRepository
        .findByCompanyIdAndNameIgnoreCase(companyId, normalizedName)
        .filter(existing -> !existing.getId().equals(id))
        .ifPresent(
            existing -> {
              throw new BusinessRuleException(
                  "A cash account with this name already exists: " + normalizedName);
            });

    model.setName(normalizedName);
    model.setChannelType(request.channelType());
    model.setBankName(trimToNull(request.bankName()));
    model.setBranchNumber(trimToNull(request.branchNumber()));
    model.setAccountNumber(trimToNull(request.accountNumber()));
    model.setPixKey(trimToNull(request.pixKey()));
    if (request.openingBalance() != null) {
      model.setOpeningBalance(money(request.openingBalance()));
    }
    model.setUpdatedBy(actorId);

    CashAccountModel saved = cashAccountRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CASH_ACCOUNT_UPDATED,
        "CASH_ACCOUNT",
        saved.getId());
    return CashAccountResponse.from(saved);
  }

  @Transactional
  public void deactivateCashAccount(UUID companyId, UUID id, UUID actorId) {
    CashAccountModel model =
        cashAccountRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Cash account not found: " + id));
    model.setActive(false);
    model.setUpdatedBy(actorId);
    cashAccountRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.CASH_ACCOUNT_DEACTIVATED,
        "CASH_ACCOUNT",
        model.getId());
  }

  // ---------------------------------------------------------------------------
  // Idempotent Transactional Payment Posting
  // ---------------------------------------------------------------------------

  @Transactional
  public PaymentResponse postPayment(
      UUID companyId, PaymentPostRequest request, String headerIdempotencyKey, UUID actorId) {
    String effectiveKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
    if (effectiveKey != null) {
      Optional<PaymentModel> existing =
          paymentRepository.findByCompanyIdAndIdempotencyKey(companyId, effectiveKey);
      if (existing.isPresent()) {
        return toPaymentResponse(companyId, existing.get());
      }
    }

    BigDecimal paymentAmount = money(request.amount());
    if (paymentAmount.compareTo(ZERO) <= 0) {
      throw new InvalidRequestException("Payment amount must be greater than zero");
    }

    CashAccountModel cashAccount = resolveActiveCashAccount(companyId, request.cashAccountId());

    // Validate allocations structure and exact sum == paymentAmount
    BigDecimal allocationTotal = ZERO;
    Map<UUID, BigDecimal> receivableAllocations = new TreeMap<>();
    Map<UUID, BigDecimal> payableAllocations = new TreeMap<>();

    for (PaymentAllocationItemRequest item : request.allocations()) {
      boolean hasReceivable = item.receivableId() != null;
      boolean hasPayable = item.payableId() != null;
      if (hasReceivable == hasPayable) {
        throw new InvalidRequestException(
            "Each allocation must reference exactly one receivableId or payableId");
      }
      if (request.direction() == PaymentDirection.RECEIPT && !hasReceivable) {
        throw new BusinessRuleException("RECEIPT payments can only be allocated to receivables");
      }
      if (request.direction() == PaymentDirection.DISBURSEMENT && !hasPayable) {
        throw new BusinessRuleException("DISBURSEMENT payments can only be allocated to payables");
      }

      BigDecimal allocAmount = money(item.amount());
      if (allocAmount.compareTo(ZERO) <= 0) {
        throw new InvalidRequestException("Allocation amount must be greater than zero");
      }
      allocationTotal = money(allocationTotal.add(allocAmount));

      if (hasReceivable) {
        receivableAllocations.merge(item.receivableId(), allocAmount, (a, b) -> money(a.add(b)));
      } else {
        payableAllocations.merge(item.payableId(), allocAmount, (a, b) -> money(a.add(b)));
      }
    }

    if (allocationTotal.compareTo(paymentAmount) != 0) {
      throw new InvalidRequestException(
          "Sum of allocation amounts ("
              + allocationTotal
              + ") must equal payment amount ("
              + paymentAmount
              + ")");
    }

    PaymentModel payment = new PaymentModel();
    payment.setCompanyId(companyId);
    payment.setDirection(request.direction());
    payment.setAmount(paymentAmount);
    payment.setPaymentDate(request.paymentDate());
    payment.setMethod(request.method());
    payment.setCashAccountId(cashAccount != null ? cashAccount.getId() : null);
    payment.setReference(trimToNull(request.reference()));
    payment.setIdempotencyKey(effectiveKey);
    payment.setRefund(false);
    payment.setStatus(PaymentStatus.POSTED);
    payment.setCreatedBy(actorId);

    PaymentModel savedPayment;
    try {
      savedPayment = paymentRepository.save(payment);
    } catch (DataIntegrityViolationException ex) {
      if (effectiveKey != null) {
        Optional<PaymentModel> existing =
            paymentRepository.findByCompanyIdAndIdempotencyKey(companyId, effectiveKey);
        if (existing.isPresent()) {
          return toPaymentResponse(companyId, existing.get());
        }
      }
      throw ex;
    }

    List<PaymentAllocationModel> savedAllocations = new ArrayList<>();
    Set<UUID> affectedSaleIds = new HashSet<>();

    for (Map.Entry<UUID, BigDecimal> entry : receivableAllocations.entrySet()) {
      UUID receivableId = entry.getKey();
      BigDecimal allocAmount = entry.getValue();

      AccountReceivableModel receivable =
          receivableRepository
              .findByIdAndCompanyIdForUpdate(receivableId, companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Account receivable not found: " + receivableId));

      if (receivable.getStatus() != ReceivableStatus.OPEN
          && receivable.getStatus() != ReceivableStatus.PARTIALLY_PAID) {
        throw new BusinessRuleException(
            "Payments can only be allocated to OPEN or PARTIALLY_PAID receivables");
      }
      if (allocAmount.compareTo(receivable.getOutstandingAmount()) > 0) {
        throw new BusinessRuleException(
            "Allocation amount ("
                + allocAmount
                + ") exceeds receivable outstanding balance ("
                + receivable.getOutstandingAmount()
                + ")");
      }

      PaymentAllocationModel allocation = new PaymentAllocationModel();
      allocation.setCompanyId(companyId);
      allocation.setPayment(savedPayment);
      allocation.setReceivable(receivable);
      allocation.setAmount(allocAmount);
      savedAllocations.add(allocationRepository.save(allocation));

      BigDecimal newAllocated = money(receivable.getAllocatedAmount().add(allocAmount));
      BigDecimal newOutstanding = money(receivable.getOriginalAmount().subtract(newAllocated));
      receivable.setAllocatedAmount(newAllocated);
      receivable.setOutstandingAmount(newOutstanding);
      receivable.setStatus(
          newOutstanding.compareTo(ZERO) == 0
              ? ReceivableStatus.PAID
              : ReceivableStatus.PARTIALLY_PAID);
      receivable.setUpdatedBy(actorId);
      receivableRepository.save(receivable);

      if (receivable.getSale() != null) {
        affectedSaleIds.add(receivable.getSale().getId());
      }
    }

    for (Map.Entry<UUID, BigDecimal> entry : payableAllocations.entrySet()) {
      UUID payableId = entry.getKey();
      BigDecimal allocAmount = entry.getValue();

      AccountPayableModel payable =
          payableRepository
              .findByIdAndCompanyIdForUpdate(payableId, companyId)
              .orElseThrow(
                  () -> new ResourceNotFoundException("Account payable not found: " + payableId));

      if (payable.getStatus() != PayableStatus.OPEN
          && payable.getStatus() != PayableStatus.PARTIALLY_PAID) {
        throw new BusinessRuleException(
            "Payments can only be allocated to OPEN or PARTIALLY_PAID payables");
      }
      if (allocAmount.compareTo(payable.getOutstandingAmount()) > 0) {
        throw new BusinessRuleException(
            "Allocation amount ("
                + allocAmount
                + ") exceeds payable outstanding balance ("
                + payable.getOutstandingAmount()
                + ")");
      }

      PaymentAllocationModel allocation = new PaymentAllocationModel();
      allocation.setCompanyId(companyId);
      allocation.setPayment(savedPayment);
      allocation.setPayableId(payable.getId());
      allocation.setAmount(allocAmount);
      savedAllocations.add(allocationRepository.save(allocation));

      BigDecimal newAllocated = money(payable.getAllocatedAmount().add(allocAmount));
      BigDecimal newOutstanding = money(payable.getOriginalAmount().subtract(newAllocated));
      payable.setAllocatedAmount(newAllocated);
      payable.setOutstandingAmount(newOutstanding);
      payable.setStatus(
          newOutstanding.compareTo(ZERO) == 0 ? PayableStatus.PAID : PayableStatus.PARTIALLY_PAID);
      payable.setUpdatedBy(actorId);
      payableRepository.save(payable);
    }

    for (UUID saleId : affectedSaleIds) {
      recalculateSaleStatus(companyId, saleId, actorId);
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYMENT_POSTED,
        "PAYMENT",
        savedPayment.getId());
    return toPaymentResponse(savedPayment, savedAllocations, cashAccount);
  }

  // ---------------------------------------------------------------------------
  // Payment Queries
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public Page<PaymentResponse> getPayments(
      UUID companyId,
      PaymentDirection direction,
      PaymentStatus status,
      PaymentMethod method,
      UUID cashAccountId,
      Boolean refund,
      LocalDate dateFrom,
      LocalDate dateTo,
      Pageable pageable) {
    Page<PaymentModel> page =
        paymentRepository.findAll(
            paymentSpecification(
                companyId, direction, status, method, cashAccountId, refund, dateFrom, dateTo),
            pageable);
    Map<UUID, String> accountNames = loadCashAccountNames(companyId);
    return page.map(
        payment -> {
          List<PaymentAllocationModel> allocations =
              allocationRepository.findByCompanyIdAndPaymentIdOrderByCreatedAtAsc(
                  companyId, payment.getId());
          return toPaymentResponse(payment, allocations, accountNames);
        });
  }

  @Transactional(readOnly = true)
  public PaymentResponse getPaymentById(UUID companyId, UUID id) {
    PaymentModel payment =
        paymentRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
    return toPaymentResponse(companyId, payment);
  }

  // ---------------------------------------------------------------------------
  // Reversal & Refund Workflows
  // ---------------------------------------------------------------------------

  @Transactional
  public PaymentResponse reversePayment(
      UUID companyId,
      UUID paymentId,
      PaymentReversalRequest request,
      String headerIdempotencyKey,
      UUID actorId) {
    String effectiveKey = trimToNull(headerIdempotencyKey);
    if (effectiveKey != null) {
      Optional<PaymentModel> existingCompensating =
          paymentRepository.findByCompanyIdAndIdempotencyKey(companyId, effectiveKey);
      if (existingCompensating.isPresent()) {
        return toPaymentResponse(companyId, existingCompensating.get());
      }
    }

    PaymentModel original =
        paymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

    if (original.getStatus() == PaymentStatus.REVERSED) {
      throw new BusinessRuleException("Payment is already reversed");
    }
    if (original.getReversesPaymentId() != null) {
      throw new BusinessRuleException("Reversal and refund events cannot be reversed directly");
    }

    List<PaymentModel> existingRefunds =
        paymentRepository.findByCompanyIdAndReversesPaymentIdAndRefundTrueAndStatus(
            companyId, original.getId(), PaymentStatus.POSTED);
    if (!existingRefunds.isEmpty()) {
      throw new BusinessRuleException("Cannot reverse a payment that already has posted refunds");
    }

    String reason = request.reason().trim();
    Instant now = Instant.now(clock);
    LocalDate reversalDate =
        request.reversalDate() != null ? request.reversalDate() : LocalDate.now(clock);

    original.setStatus(PaymentStatus.REVERSED);
    original.setReversalReason(reason);
    original.setReversedAt(now);
    original.setReversedBy(actorId);
    paymentRepository.save(original);

    PaymentModel compensating = new PaymentModel();
    compensating.setCompanyId(companyId);
    compensating.setDirection(
        original.getDirection() == PaymentDirection.RECEIPT
            ? PaymentDirection.DISBURSEMENT
            : PaymentDirection.RECEIPT);
    compensating.setAmount(original.getAmount());
    compensating.setPaymentDate(reversalDate);
    compensating.setMethod(original.getMethod());
    compensating.setCashAccountId(original.getCashAccountId());
    compensating.setReference("REVERSAL:" + original.getId());
    compensating.setIdempotencyKey(effectiveKey);
    compensating.setRefund(false);
    compensating.setReversesPaymentId(original.getId());
    compensating.setStatus(PaymentStatus.POSTED);
    compensating.setReversalReason(reason);
    compensating.setCreatedBy(actorId);
    PaymentModel savedCompensating = paymentRepository.save(compensating);

    List<PaymentAllocationModel> allocations =
        allocationRepository.findByCompanyIdAndPaymentIdOrderByCreatedAtAsc(
            companyId, original.getId());

    Map<UUID, BigDecimal> receivableRestore = new TreeMap<>();
    Map<UUID, BigDecimal> payableRestore = new TreeMap<>();
    for (PaymentAllocationModel alloc : allocations) {
      if (alloc.getReceivable() != null) {
        receivableRestore.merge(
            alloc.getReceivable().getId(), alloc.getAmount(), (a, b) -> money(a.add(b)));
      } else if (alloc.getPayableId() != null) {
        payableRestore.merge(alloc.getPayableId(), alloc.getAmount(), (a, b) -> money(a.add(b)));
      }
    }

    Set<UUID> affectedSaleIds = new HashSet<>();
    for (Map.Entry<UUID, BigDecimal> entry : receivableRestore.entrySet()) {
      AccountReceivableModel receivable =
          receivableRepository
              .findByIdAndCompanyIdForUpdate(entry.getKey(), companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Account receivable not found: " + entry.getKey()));
      BigDecimal newAllocated =
          money(receivable.getAllocatedAmount().subtract(entry.getValue())).max(ZERO);
      BigDecimal newOutstanding = money(receivable.getOriginalAmount().subtract(newAllocated));
      receivable.setAllocatedAmount(newAllocated);
      receivable.setOutstandingAmount(newOutstanding);
      if (receivable.getStatus() != ReceivableStatus.CANCELLED
          && receivable.getStatus() != ReceivableStatus.WRITTEN_OFF) {
        receivable.setStatus(
            newAllocated.compareTo(ZERO) > 0
                ? ReceivableStatus.PARTIALLY_PAID
                : ReceivableStatus.OPEN);
      }
      receivable.setUpdatedBy(actorId);
      receivableRepository.save(receivable);
      if (receivable.getSale() != null) {
        affectedSaleIds.add(receivable.getSale().getId());
      }
    }

    for (Map.Entry<UUID, BigDecimal> entry : payableRestore.entrySet()) {
      AccountPayableModel payable =
          payableRepository
              .findByIdAndCompanyIdForUpdate(entry.getKey(), companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Account payable not found: " + entry.getKey()));
      BigDecimal newAllocated =
          money(payable.getAllocatedAmount().subtract(entry.getValue())).max(ZERO);
      BigDecimal newOutstanding = money(payable.getOriginalAmount().subtract(newAllocated));
      payable.setAllocatedAmount(newAllocated);
      payable.setOutstandingAmount(newOutstanding);
      if (payable.getStatus() != PayableStatus.CANCELLED
          && payable.getStatus() != PayableStatus.WRITTEN_OFF) {
        payable.setStatus(
            newAllocated.compareTo(ZERO) > 0 ? PayableStatus.PARTIALLY_PAID : PayableStatus.OPEN);
      }
      payable.setUpdatedBy(actorId);
      payableRepository.save(payable);
    }

    for (UUID saleId : affectedSaleIds) {
      recalculateSaleStatus(companyId, saleId, actorId);
    }

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYMENT_REVERSED,
        "PAYMENT",
        original.getId());
    return toPaymentResponse(companyId, savedCompensating);
  }

  @Transactional
  public PaymentResponse refundPayment(
      UUID companyId,
      UUID paymentId,
      PaymentRefundRequest request,
      String headerIdempotencyKey,
      UUID actorId) {
    String effectiveKey = trimToNull(headerIdempotencyKey);
    if (effectiveKey != null) {
      Optional<PaymentModel> existingRefund =
          paymentRepository.findByCompanyIdAndIdempotencyKey(companyId, effectiveKey);
      if (existingRefund.isPresent()) {
        return toPaymentResponse(companyId, existingRefund.get());
      }
    }

    PaymentModel original =
        paymentRepository
            .findByIdAndCompanyIdForUpdate(paymentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

    if (original.getStatus() != PaymentStatus.POSTED) {
      throw new BusinessRuleException("Only POSTED payments can be refunded");
    }
    if (original.getDirection() != PaymentDirection.RECEIPT || original.isRefund()) {
      throw new BusinessRuleException("Refunds can only be issued against RECEIPT payments");
    }

    BigDecimal refundAmount = money(request.amount());
    if (refundAmount.compareTo(ZERO) <= 0) {
      throw new InvalidRequestException("Refund amount must be greater than zero");
    }

    List<PaymentModel> priorRefunds =
        paymentRepository.findByCompanyIdAndReversesPaymentIdAndRefundTrueAndStatus(
            companyId, original.getId(), PaymentStatus.POSTED);
    BigDecimal alreadyRefunded =
        priorRefunds.stream().map(PaymentModel::getAmount).reduce(ZERO, (a, b) -> money(a.add(b)));
    BigDecimal remainingRefundable = money(original.getAmount().subtract(alreadyRefunded));
    if (refundAmount.compareTo(remainingRefundable) > 0) {
      throw new BusinessRuleException(
          "Refund amount ("
              + refundAmount
              + ") exceeds remaining refundable amount ("
              + remainingRefundable
              + ")");
    }

    CashAccountModel cashAccount =
        resolveActiveCashAccount(
            companyId,
            request.cashAccountId() != null
                ? request.cashAccountId()
                : original.getCashAccountId());

    PaymentModel refund = new PaymentModel();
    refund.setCompanyId(companyId);
    refund.setDirection(PaymentDirection.DISBURSEMENT);
    refund.setAmount(refundAmount);
    refund.setPaymentDate(request.paymentDate());
    refund.setMethod(request.method());
    refund.setCashAccountId(cashAccount != null ? cashAccount.getId() : null);
    refund.setReference(
        trimToNull(request.reference()) != null
            ? trimToNull(request.reference())
            : "REFUND:" + original.getId());
    refund.setIdempotencyKey(effectiveKey);
    refund.setRefund(true);
    refund.setReversesPaymentId(original.getId());
    refund.setStatus(PaymentStatus.POSTED);
    refund.setReversalReason(request.reason().trim());
    refund.setCreatedBy(actorId);

    PaymentModel savedRefund = paymentRepository.save(refund);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYMENT_REFUNDED,
        "PAYMENT",
        savedRefund.getId());
    return toPaymentResponse(savedRefund, List.of(), cashAccount);
  }

  // ---------------------------------------------------------------------------
  // Cash-Flow Queries & Summaries (ADR 0005 - Cash Basis)
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public CashFlowSummaryResponse getCashFlowSummary(
      UUID companyId,
      LocalDate dateFrom,
      LocalDate dateTo,
      UUID cashAccountId,
      PaymentMethod method) {
    if (dateFrom != null && dateTo != null && dateTo.isBefore(dateFrom)) {
      throw new InvalidRequestException("dateTo must not be before dateFrom");
    }

    Specification<PaymentModel> cashFlowSpecification =
        paymentSpecification(
                companyId,
                null,
                PaymentStatus.POSTED,
                method,
                cashAccountId,
                null,
                dateFrom,
                dateTo)
            .and(
                (root, query, criteriaBuilder) ->
                    criteriaBuilder.or(
                        criteriaBuilder.isNull(root.get("reversesPaymentId")),
                        criteriaBuilder.isTrue(root.get("refund"))));
    List<PaymentModel> payments =
        paymentRepository.findAll(
            cashFlowSpecification,
            Sort.by(Sort.Order.asc("paymentDate"), Sort.Order.asc("createdAt")));
    Map<UUID, String> accountNames = loadCashAccountNames(companyId);

    BigDecimal totalInflows = ZERO;
    BigDecimal totalOutflows = ZERO;
    BigDecimal totalRefunds = ZERO;

    Map<PaymentMethod, MutableFlowTotals> byMethodMap = new LinkedHashMap<>();
    Map<UUID, MutableFlowTotals> byAccountMap = new LinkedHashMap<>();
    Map<LocalDate, MutableFlowTotals> byDateMap = new TreeMap<>();

    for (PaymentModel payment : payments) {
      BigDecimal amt = money(payment.getAmount());
      boolean isInflow = payment.getDirection() == PaymentDirection.RECEIPT;

      if (isInflow) {
        totalInflows = money(totalInflows.add(amt));
      } else {
        totalOutflows = money(totalOutflows.add(amt));
        if (payment.isRefund()) {
          totalRefunds = money(totalRefunds.add(amt));
        }
      }

      byMethodMap
          .computeIfAbsent(payment.getMethod(), ignored -> new MutableFlowTotals())
          .add(isInflow, amt);

      UUID accountKey = payment.getCashAccountId();
      byAccountMap
          .computeIfAbsent(accountKey, ignored -> new MutableFlowTotals())
          .add(isInflow, amt);

      byDateMap
          .computeIfAbsent(payment.getPaymentDate(), ignored -> new MutableFlowTotals())
          .add(isInflow, amt);
    }

    BigDecimal netCashMovement = money(totalInflows.subtract(totalOutflows));

    List<CashFlowSummaryResponse.MethodCashFlowBreakdown> byMethod =
        byMethodMap.entrySet().stream()
            .map(
                e ->
                    new CashFlowSummaryResponse.MethodCashFlowBreakdown(
                        e.getKey(),
                        e.getValue().inflows,
                        e.getValue().outflows,
                        e.getValue().net(),
                        e.getValue().count))
            .toList();

    List<CashFlowSummaryResponse.CashAccountCashFlowBreakdown> byCashAccount =
        byAccountMap.entrySet().stream()
            .map(
                e ->
                    new CashFlowSummaryResponse.CashAccountCashFlowBreakdown(
                        e.getKey(),
                        e.getKey() == null
                            ? "Sem conta vinculada"
                            : accountNames.getOrDefault(e.getKey(), e.getKey().toString()),
                        e.getValue().inflows,
                        e.getValue().outflows,
                        e.getValue().net(),
                        e.getValue().count))
            .toList();

    List<CashFlowSummaryResponse.DailyCashFlowPoint> dailyMovements =
        byDateMap.entrySet().stream()
            .map(
                e ->
                    new CashFlowSummaryResponse.DailyCashFlowPoint(
                        e.getKey(),
                        e.getValue().inflows,
                        e.getValue().outflows,
                        e.getValue().net()))
            .toList();

    return new CashFlowSummaryResponse(
        "CASH_BASIS",
        "paymentDate",
        CASH_FLOW_FORMULA,
        dateFrom,
        dateTo,
        totalInflows,
        totalOutflows,
        totalRefunds,
        netCashMovement,
        payments.size(),
        byMethod,
        byCashAccount,
        dailyMovements);
  }

  // ---------------------------------------------------------------------------
  // Balance Reconciliation
  // ---------------------------------------------------------------------------

  @Transactional
  public BalanceReconciliationResponse reconcileBalances(UUID companyId, UUID actorId) {
    List<AccountReceivableModel> receivables = receivableRepository.findAllByCompanyId(companyId);
    List<AccountPayableModel> payables = payableRepository.findAllByCompanyId(companyId);
    List<PaymentAllocationModel> postedAllocations =
        allocationRepository.findAllByCompanyIdAndPaymentStatus(companyId, PaymentStatus.POSTED);

    Map<UUID, BigDecimal> receivableAllocatedMap = new HashMap<>();
    Map<UUID, BigDecimal> payableAllocatedMap = new HashMap<>();

    for (PaymentAllocationModel alloc : postedAllocations) {
      if (alloc.getReceivable() != null) {
        receivableAllocatedMap.merge(
            alloc.getReceivable().getId(), money(alloc.getAmount()), (a, b) -> money(a.add(b)));
      } else if (alloc.getPayableId() != null) {
        payableAllocatedMap.merge(
            alloc.getPayableId(), money(alloc.getAmount()), (a, b) -> money(a.add(b)));
      }
    }

    List<BalanceReconciliationResponse.BalanceDiscrepancy> discrepancies = new ArrayList<>();
    BigDecimal totalReceivableOutstanding = ZERO;
    BigDecimal totalPayableOutstanding = ZERO;

    for (AccountReceivableModel receivable : receivables) {
      totalReceivableOutstanding =
          money(totalReceivableOutstanding.add(receivable.getOutstandingAmount()));

      BigDecimal computedAllocated = receivableAllocatedMap.getOrDefault(receivable.getId(), ZERO);
      BigDecimal computedOutstanding =
          (receivable.getStatus() == ReceivableStatus.CANCELLED
                  || receivable.getStatus() == ReceivableStatus.WRITTEN_OFF)
              ? ZERO
              : money(receivable.getOriginalAmount().subtract(computedAllocated));

      if (receivable.getAllocatedAmount().compareTo(computedAllocated) != 0
          || receivable.getOutstandingAmount().compareTo(computedOutstanding) != 0) {
        discrepancies.add(
            new BalanceReconciliationResponse.BalanceDiscrepancy(
                "ACCOUNT_RECEIVABLE",
                receivable.getId(),
                receivable.getOriginalAmount(),
                receivable.getAllocatedAmount(),
                computedAllocated,
                receivable.getOutstandingAmount(),
                computedOutstanding));
      }
    }

    for (AccountPayableModel payable : payables) {
      totalPayableOutstanding = money(totalPayableOutstanding.add(payable.getOutstandingAmount()));

      BigDecimal computedAllocated = payableAllocatedMap.getOrDefault(payable.getId(), ZERO);
      BigDecimal computedOutstanding =
          (payable.getStatus() == PayableStatus.CANCELLED
                  || payable.getStatus() == PayableStatus.WRITTEN_OFF)
              ? ZERO
              : money(payable.getOriginalAmount().subtract(computedAllocated));

      if (payable.getAllocatedAmount().compareTo(computedAllocated) != 0
          || payable.getOutstandingAmount().compareTo(computedOutstanding) != 0) {
        discrepancies.add(
            new BalanceReconciliationResponse.BalanceDiscrepancy(
                "ACCOUNT_PAYABLE",
                payable.getId(),
                payable.getOriginalAmount(),
                payable.getAllocatedAmount(),
                computedAllocated,
                payable.getOutstandingAmount(),
                computedOutstanding));
      }
    }

    Instant now = Instant.now(clock);
    if (actorId != null) {
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.BALANCE_RECONCILIATION_EXECUTED,
          "RECONCILIATION",
          null);
    }

    return new BalanceReconciliationResponse(
        now,
        receivables.size(),
        payables.size(),
        discrepancies.isEmpty(),
        totalReceivableOutstanding,
        totalPayableOutstanding,
        discrepancies);
  }

  // ---------------------------------------------------------------------------
  // Internal Helpers
  // ---------------------------------------------------------------------------

  private Specification<PaymentModel> paymentSpecification(
      UUID companyId,
      PaymentDirection direction,
      PaymentStatus status,
      PaymentMethod method,
      UUID cashAccountId,
      Boolean refund,
      LocalDate dateFrom,
      LocalDate dateTo) {
    return (root, query, criteriaBuilder) -> {
      List<Predicate> predicates = new ArrayList<>();
      predicates.add(criteriaBuilder.equal(root.get("companyId"), companyId));
      if (direction != null) {
        predicates.add(criteriaBuilder.equal(root.get("direction"), direction));
      }
      if (status != null) {
        predicates.add(criteriaBuilder.equal(root.get("status"), status));
      }
      if (method != null) {
        predicates.add(criteriaBuilder.equal(root.get("method"), method));
      }
      if (cashAccountId != null) {
        predicates.add(criteriaBuilder.equal(root.get("cashAccountId"), cashAccountId));
      }
      if (refund != null) {
        predicates.add(criteriaBuilder.equal(root.get("refund"), refund));
      }
      if (dateFrom != null) {
        predicates.add(
            criteriaBuilder.greaterThanOrEqualTo(root.<LocalDate>get("paymentDate"), dateFrom));
      }
      if (dateTo != null) {
        predicates.add(
            criteriaBuilder.lessThanOrEqualTo(root.<LocalDate>get("paymentDate"), dateTo));
      }
      return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
    };
  }

  private void recalculateSaleStatus(UUID companyId, UUID saleId, UUID actorId) {
    Optional<SaleModel> optionalSale =
        saleRepository.findWithCustomerByIdAndCompanyId(saleId, companyId);
    if (optionalSale.isEmpty()) {
      return;
    }
    SaleModel sale = optionalSale.get();
    if (sale.getStatus() == SaleStatus.DRAFT
        || sale.getStatus() == SaleStatus.CANCELLED
        || sale.getStatus() == SaleStatus.REFUNDED) {
      return;
    }

    List<AccountReceivableModel> installments =
        receivableRepository.findByCompanyIdAndSaleIdOrderByInstallmentNumberAsc(companyId, saleId);
    BigDecimal totalAllocated = ZERO;
    BigDecimal totalOutstanding = ZERO;
    for (AccountReceivableModel inst : installments) {
      totalAllocated = money(totalAllocated.add(inst.getAllocatedAmount()));
      totalOutstanding = money(totalOutstanding.add(inst.getOutstandingAmount()));
    }

    SaleStatus nextStatus;
    if (totalOutstanding.compareTo(ZERO) == 0 && totalAllocated.compareTo(ZERO) > 0) {
      nextStatus = SaleStatus.PAID;
    } else if (totalAllocated.compareTo(ZERO) > 0) {
      nextStatus = SaleStatus.PARTIALLY_PAID;
    } else {
      nextStatus = SaleStatus.PENDING;
    }

    if (sale.getStatus() != nextStatus) {
      sale.setStatus(nextStatus);
      sale.setUpdatedBy(actorId);
      saleRepository.save(sale);
    }
  }

  private CashAccountModel resolveActiveCashAccount(UUID companyId, UUID cashAccountId) {
    if (cashAccountId == null) {
      return null;
    }
    CashAccountModel account =
        cashAccountRepository
            .findByIdAndCompanyId(cashAccountId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Cash account not found: " + cashAccountId));
    if (!account.isActive()) {
      throw new BusinessRuleException("Cannot post payment using an inactive cash account");
    }
    return account;
  }

  private Map<UUID, String> loadCashAccountNames(UUID companyId) {
    Map<UUID, String> map = new HashMap<>();
    for (CashAccountModel account :
        cashAccountRepository.findAllByCompanyIdOrderByNameAsc(companyId)) {
      map.put(account.getId(), account.getName());
    }
    return map;
  }

  private PaymentResponse toPaymentResponse(UUID companyId, PaymentModel payment) {
    List<PaymentAllocationModel> allocations =
        allocationRepository.findByCompanyIdAndPaymentIdOrderByCreatedAtAsc(
            companyId, payment.getId());
    CashAccountModel account =
        payment.getCashAccountId() != null
            ? cashAccountRepository
                .findByIdAndCompanyId(payment.getCashAccountId(), companyId)
                .orElse(null)
            : null;
    return toPaymentResponse(payment, allocations, account);
  }

  private PaymentResponse toPaymentResponse(
      PaymentModel payment,
      List<PaymentAllocationModel> allocations,
      CashAccountModel cashAccount) {
    String accountName = cashAccount != null ? cashAccount.getName() : null;
    return buildPaymentResponse(payment, allocations, accountName);
  }

  private PaymentResponse toPaymentResponse(
      PaymentModel payment,
      List<PaymentAllocationModel> allocations,
      Map<UUID, String> accountNames) {
    String accountName =
        payment.getCashAccountId() != null ? accountNames.get(payment.getCashAccountId()) : null;
    return buildPaymentResponse(payment, allocations, accountName);
  }

  private PaymentResponse buildPaymentResponse(
      PaymentModel payment, List<PaymentAllocationModel> allocations, String accountName) {
    List<PaymentAllocationDetailResponse> allocResponses =
        allocations.stream()
            .sorted(
                Comparator.comparing(
                    PaymentAllocationModel::getId, Comparator.nullsLast(Comparator.naturalOrder())))
            .map(PaymentAllocationDetailResponse::from)
            .toList();

    return new PaymentResponse(
        payment.getId(),
        payment.getDirection(),
        payment.getAmount(),
        payment.getPaymentDate(),
        payment.getMethod(),
        payment.getCashAccountId(),
        accountName,
        payment.getReference(),
        payment.isRefund(),
        payment.getReversesPaymentId(),
        payment.getStatus(),
        payment.getIdempotencyKey(),
        payment.getReversalReason(),
        payment.getReversedAt(),
        payment.getReversedBy(),
        payment.getCreatedBy(),
        payment.getCreatedAt(),
        allocResponses);
  }

  private static String resolveIdempotencyKey(String headerKey, String bodyKey) {
    String h = trimToNull(headerKey);
    String b = trimToNull(bodyKey);
    if (h != null && b != null && !h.equals(b)) {
      throw new InvalidRequestException(
          "Conflicting Idempotency-Key header and idempotencyKey body value");
    }
    String key = h != null ? h : b;
    if (key != null && key.length() > 128) {
      throw new InvalidRequestException("Idempotency key must not exceed 128 characters");
    }
    return key;
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static final class MutableFlowTotals {
    BigDecimal inflows = ZERO;
    BigDecimal outflows = ZERO;
    int count = 0;

    void add(boolean isInflow, BigDecimal amount) {
      if (isInflow) {
        inflows = money(inflows.add(amount));
      } else {
        outflows = money(outflows.add(amount));
      }
      count++;
    }

    BigDecimal net() {
      return money(inflows.subtract(outflows));
    }
  }
}
