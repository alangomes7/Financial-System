package br.com.financial.expense;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.sale.PaymentAllocationModel;
import br.com.financial.sale.PaymentAllocationRepository;
import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentModel;
import br.com.financial.sale.PaymentRepository;
import br.com.financial.sale.PaymentStatus;
import br.com.financial.sale.ReasonRequest;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.supplier.SupplierModel;
import br.com.financial.supplier.SupplierRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ExpenseService {

  private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final BigDecimal ZERO = new BigDecimal("0.00");

  private static final Map<String, Set<String>> ALLOWED_CONTENT_TYPES =
      Map.of(
          "application/pdf", Set.of(".pdf"),
          "image/png", Set.of(".png"),
          "image/jpeg", Set.of(".jpg", ".jpeg"),
          "image/webp", Set.of(".webp"),
          "text/csv", Set.of(".csv"),
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Set.of(".xlsx"));

  private final ExpenseCategoryRepository categoryRepository;
  private final ExpenseRepository expenseRepository;
  private final AccountPayableRepository payableRepository;
  private final ExpenseAttachmentRepository attachmentRepository;
  private final SupplierRepository supplierRepository;
  private final PaymentRepository paymentRepository;
  private final PaymentAllocationRepository allocationRepository;
  private final AttachmentStorage attachmentStorage;
  private final AttachmentProperties attachmentProperties;
  private final AuditService auditService;
  private final Clock clock;

  @Autowired
  public ExpenseService(
      ExpenseCategoryRepository categoryRepository,
      ExpenseRepository expenseRepository,
      AccountPayableRepository payableRepository,
      ExpenseAttachmentRepository attachmentRepository,
      SupplierRepository supplierRepository,
      PaymentRepository paymentRepository,
      PaymentAllocationRepository allocationRepository,
      AttachmentStorage attachmentStorage,
      AttachmentProperties attachmentProperties,
      AuditService auditService) {
    this(
        categoryRepository,
        expenseRepository,
        payableRepository,
        attachmentRepository,
        supplierRepository,
        paymentRepository,
        allocationRepository,
        attachmentStorage,
        attachmentProperties,
        auditService,
        Clock.system(BUSINESS_ZONE));
  }

  ExpenseService(
      ExpenseCategoryRepository categoryRepository,
      ExpenseRepository expenseRepository,
      AccountPayableRepository payableRepository,
      ExpenseAttachmentRepository attachmentRepository,
      SupplierRepository supplierRepository,
      PaymentRepository paymentRepository,
      PaymentAllocationRepository allocationRepository,
      AttachmentStorage attachmentStorage,
      AttachmentProperties attachmentProperties,
      AuditService auditService,
      Clock clock) {
    this.categoryRepository = categoryRepository;
    this.expenseRepository = expenseRepository;
    this.payableRepository = payableRepository;
    this.attachmentRepository = attachmentRepository;
    this.supplierRepository = supplierRepository;
    this.paymentRepository = paymentRepository;
    this.allocationRepository = allocationRepository;
    this.attachmentStorage = attachmentStorage;
    this.attachmentProperties = attachmentProperties;
    this.auditService = auditService;
    this.clock = clock;
  }

  // ---------------------------------------------------------------------------
  // Expense Categories
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<ExpenseCategoryResponse> getCategories(UUID companyId, Boolean active) {
    List<ExpenseCategoryModel> categories =
        active == null
            ? categoryRepository.findAllByCompanyIdOrderByNameAsc(companyId)
            : categoryRepository.findByCompanyIdAndActiveOrderByNameAsc(companyId, active);
    return categories.stream().map(ExpenseCategoryResponse::from).toList();
  }

  @Transactional
  public ExpenseCategoryResponse createCategory(
      UUID companyId, ExpenseCategoryRequest request, UUID actorId) {
    String normalizedName = request.name().trim();
    categoryRepository
        .findByCompanyIdAndNameIgnoreCase(companyId, normalizedName)
        .ifPresent(
            existing -> {
              throw new BusinessRuleException(
                  "An expense category with this name already exists: " + normalizedName);
            });

    ExpenseCategoryModel model = new ExpenseCategoryModel();
    model.setCompanyId(companyId);
    model.setName(normalizedName);
    model.setDescription(trimToNull(request.description()));
    model.setActive(true);
    model.setCreatedBy(actorId);
    model.setUpdatedBy(actorId);

    ExpenseCategoryModel saved = categoryRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_CATEGORY_CREATED,
        "EXPENSE_CATEGORY",
        saved.getId());
    return ExpenseCategoryResponse.from(saved);
  }

  @Transactional
  public ExpenseCategoryResponse updateCategory(
      UUID companyId, UUID id, ExpenseCategoryRequest request, UUID actorId) {
    ExpenseCategoryModel model =
        categoryRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense category not found: " + id));

    String normalizedName = request.name().trim();
    categoryRepository
        .findByCompanyIdAndNameIgnoreCase(companyId, normalizedName)
        .filter(existing -> !existing.getId().equals(id))
        .ifPresent(
            existing -> {
              throw new BusinessRuleException(
                  "An expense category with this name already exists: " + normalizedName);
            });

    model.setName(normalizedName);
    model.setDescription(trimToNull(request.description()));
    model.setUpdatedBy(actorId);

    ExpenseCategoryModel saved = categoryRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_CATEGORY_UPDATED,
        "EXPENSE_CATEGORY",
        saved.getId());
    return ExpenseCategoryResponse.from(saved);
  }

  @Transactional
  public void deactivateCategory(UUID companyId, UUID id, UUID actorId) {
    ExpenseCategoryModel model =
        categoryRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense category not found: " + id));
    model.setActive(false);
    model.setUpdatedBy(actorId);
    categoryRepository.save(model);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_CATEGORY_DEACTIVATED,
        "EXPENSE_CATEGORY",
        model.getId());
  }

  // ---------------------------------------------------------------------------
  // Expenses
  // ---------------------------------------------------------------------------

  @Transactional
  public ExpenseResponse createExpense(UUID companyId, ExpenseCreateRequest request, UUID actorId) {
    ExpenseCategoryModel category =
        categoryRepository
            .findByIdAndCompanyId(request.categoryId(), companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Expense category not found: " + request.categoryId()));
    if (!category.isActive()) {
      throw new BusinessRuleException("Cannot create an expense with an inactive category");
    }

    SupplierModel supplier = null;
    if (request.supplierId() != null) {
      supplier =
          supplierRepository
              .findByIdAndCompanyId(request.supplierId(), companyId)
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException("Supplier not found: " + request.supplierId()));
      if (!supplier.isActive()) {
        throw new BusinessRuleException("Cannot create an expense for an inactive supplier");
      }
    }
    String resolvedSupplierName = trimToNull(request.supplierName());
    if (resolvedSupplierName == null && supplier != null) {
      resolvedSupplierName = supplierDisplayName(supplier);
    }

    BigDecimal amount = money(request.amount());
    if (amount.compareTo(ZERO) <= 0) {
      throw new InvalidRequestException("Expense amount must be greater than zero");
    }

    boolean recurring = Boolean.TRUE.equals(request.recurring());
    RecurrenceInterval interval = request.recurrenceInterval();
    Integer occurrences = request.recurrenceOccurrences();

    if (recurring) {
      if (interval == null || occurrences == null) {
        throw new InvalidRequestException(
            "Recurring expenses require both recurrenceInterval and recurrenceOccurrences");
      }
      if (occurrences < 2 || occurrences > 60) {
        throw new InvalidRequestException("Recurrence occurrences must be between 2 and 60");
      }
    } else if (interval != null || occurrences != null) {
      throw new InvalidRequestException(
          "recurrenceInterval and recurrenceOccurrences are only allowed when recurring is true");
    }

    int installmentCount = recurring ? occurrences : 1;
    BigDecimal totalAmount = money(amount.multiply(BigDecimal.valueOf(installmentCount)));

    ExpenseModel expense = new ExpenseModel();
    expense.setCompanyId(companyId);
    expense.setCategory(category);
    expense.setSupplier(supplier);
    expense.setSupplierName(resolvedSupplierName);
    expense.setDescription(request.description().trim());
    expense.setAmount(amount);
    expense.setTotalAmount(totalAmount);
    expense.setIssueDate(request.issueDate());
    expense.setDueDate(request.dueDate());
    expense.setRecurring(recurring);
    expense.setRecurrenceInterval(recurring ? interval : null);
    expense.setRecurrenceOccurrences(recurring ? occurrences : null);
    expense.setStatus(ExpenseStatus.POSTED);
    expense.setNotes(trimToNull(request.notes()));
    expense.setCreatedBy(actorId);
    expense.setUpdatedBy(actorId);

    ExpenseModel savedExpense = expenseRepository.save(expense);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_CREATED,
        "EXPENSE",
        savedExpense.getId());

    List<AccountPayableModel> createdPayables = new ArrayList<>();
    for (int i = 1; i <= installmentCount; i++) {
      LocalDate installmentDueDate =
          recurring ? interval.advance(request.dueDate(), i - 1) : request.dueDate();

      AccountPayableModel payable = new AccountPayableModel();
      payable.setCompanyId(companyId);
      payable.setExpense(savedExpense);
      payable.setSupplier(supplier);
      payable.setSupplierName(resolvedSupplierName);
      payable.setInstallmentNumber(i);
      payable.setInstallmentCount(installmentCount);
      payable.setOriginalAmount(amount);
      payable.setAllocatedAmount(ZERO);
      payable.setOutstandingAmount(amount);
      payable.setDueDate(installmentDueDate);
      payable.setStatus(PayableStatus.OPEN);
      payable.setCreatedBy(actorId);
      payable.setUpdatedBy(actorId);

      AccountPayableModel savedPayable = payableRepository.save(payable);
      createdPayables.add(savedPayable);
      auditService.record(
          companyId,
          actorId,
          AccountType.COMPANY,
          AuditAction.PAYABLE_CREATED,
          "ACCOUNT_PAYABLE",
          savedPayable.getId());
    }

    return buildExpenseResponse(savedExpense, createdPayables, Map.of(), List.of());
  }

  @Transactional(readOnly = true)
  public Page<ExpenseResponse> getExpenses(
      UUID companyId,
      String search,
      UUID categoryId,
      UUID supplierId,
      ExpenseStatus status,
      Boolean recurring,
      LocalDate issueFrom,
      LocalDate issueTo,
      Pageable pageable) {
    Page<ExpenseModel> page =
        expenseRepository.searchExpenses(
            companyId,
            trimToNull(search),
            categoryId,
            supplierId,
            status,
            recurring,
            issueFrom,
            issueTo,
            pageable);
    return page.map(
        expense -> {
          List<AccountPayableModel> payables =
              payableRepository.findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
                  companyId, expense.getId());
          List<ExpenseAttachmentModel> attachments =
              attachmentRepository.findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(
                  companyId, expense.getId());
          return buildExpenseResponse(expense, payables, Map.of(), attachments);
        });
  }

  @Transactional(readOnly = true)
  public ExpenseResponse getExpenseById(UUID companyId, UUID id) {
    ExpenseModel expense =
        expenseRepository
            .findWithDetailsByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + id));
    List<AccountPayableModel> payables =
        payableRepository.findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
            companyId, expense.getId());
    List<UUID> payableIds = payables.stream().map(AccountPayableModel::getId).toList();
    Map<UUID, List<PayablePaymentAllocationResponse>> allocationsByPayable =
        groupAllocationsByPayable(companyId, payableIds);
    List<ExpenseAttachmentModel> attachments =
        attachmentRepository.findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(
            companyId, expense.getId());
    return buildExpenseResponse(expense, payables, allocationsByPayable, attachments);
  }

  @Transactional
  public ExpenseResponse cancelExpense(
      UUID companyId, UUID id, ReasonRequest request, UUID actorId) {
    ExpenseModel expense =
        expenseRepository
            .findWithDetailsByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + id));

    if (expense.getStatus() == ExpenseStatus.CANCELLED) {
      throw new BusinessRuleException("Expense is already cancelled");
    }

    List<AccountPayableModel> payables =
        payableRepository.findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
            companyId, expense.getId());
    for (AccountPayableModel payable : payables) {
      if (payable.getAllocatedAmount().compareTo(ZERO) > 0
          || payable.getStatus() == PayableStatus.PAID
          || payable.getStatus() == PayableStatus.PARTIALLY_PAID
          || payable.getStatus() == PayableStatus.WRITTEN_OFF) {
        throw new BusinessRuleException(
            "Cannot cancel an expense with paid, partially paid, or written-off payables");
      }
    }

    String reason = request.reason().trim();
    Instant now = Instant.now(clock);

    for (AccountPayableModel payable : payables) {
      if (payable.getStatus() == PayableStatus.OPEN) {
        payable.setStatus(PayableStatus.CANCELLED);
        payable.setOutstandingAmount(ZERO);
        payable.setCancellationReason(reason);
        payable.setCancelledAt(now);
        payable.setCancelledBy(actorId);
        payable.setUpdatedBy(actorId);
        payableRepository.save(payable);
        auditService.record(
            companyId,
            actorId,
            AccountType.COMPANY,
            AuditAction.PAYABLE_CANCELLED,
            "ACCOUNT_PAYABLE",
            payable.getId());
      }
    }

    expense.setStatus(ExpenseStatus.CANCELLED);
    expense.setCancellationReason(reason);
    expense.setCancelledAt(now);
    expense.setCancelledBy(actorId);
    expense.setUpdatedBy(actorId);
    ExpenseModel savedExpense = expenseRepository.save(expense);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_CANCELLED,
        "EXPENSE",
        savedExpense.getId());

    List<ExpenseAttachmentModel> attachments =
        attachmentRepository.findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(
            companyId, savedExpense.getId());
    return buildExpenseResponse(savedExpense, payables, Map.of(), attachments);
  }

  // ---------------------------------------------------------------------------
  // Accounts Payable & Disbursements
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public Page<AccountPayableResponse> getPayables(
      UUID companyId,
      String search,
      UUID supplierId,
      UUID expenseId,
      UUID categoryId,
      PayableStatus status,
      LocalDate dueFrom,
      LocalDate dueTo,
      Pageable pageable) {
    LocalDate today = today();
    PayableStatus queryStatus = status == PayableStatus.OVERDUE ? null : status;
    Boolean overdueFilter = status == PayableStatus.OVERDUE ? Boolean.TRUE : null;
    Boolean nonOverdueOpenFilter = status == PayableStatus.OPEN ? Boolean.TRUE : null;

    Page<AccountPayableModel> page =
        payableRepository.searchPayables(
            companyId,
            trimToNull(search),
            supplierId,
            expenseId,
            categoryId,
            queryStatus,
            overdueFilter,
            nonOverdueOpenFilter,
            dueFrom,
            dueTo,
            today,
            pageable);

    return page.map(payable -> buildPayableResponse(payable, List.of(), today));
  }

  @Transactional(readOnly = true)
  public AccountPayableResponse getPayableById(UUID companyId, UUID id) {
    AccountPayableModel payable =
        payableRepository
            .findWithDetailsByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Account payable not found: " + id));
    List<PayablePaymentAllocationResponse> history =
        allocationRepository.findByCompanyIdAndPayableIdOrderByCreatedAtDesc(companyId, id).stream()
            .map(PayablePaymentAllocationResponse::from)
            .toList();
    return buildPayableResponse(payable, history, today());
  }

  @Transactional
  public AccountPayableResponse recordPayablePayment(
      UUID companyId, UUID payableId, PayablePaymentRequest request, UUID actorId) {
    AccountPayableModel payable =
        payableRepository
            .findByIdAndCompanyIdForUpdate(payableId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Account payable not found: " + payableId));

    if (payable.getStatus() != PayableStatus.OPEN
        && payable.getStatus() != PayableStatus.PARTIALLY_PAID) {
      throw new BusinessRuleException(
          "Payments can only be registered against OPEN or PARTIALLY_PAID payables");
    }

    BigDecimal paymentAmount = money(request.amount());
    if (paymentAmount.compareTo(ZERO) <= 0) {
      throw new InvalidRequestException("Payment amount must be greater than zero");
    }
    if (paymentAmount.compareTo(payable.getOutstandingAmount()) > 0) {
      throw new BusinessRuleException(
          "Payment amount exceeds the payable outstanding balance of "
              + payable.getOutstandingAmount());
    }

    PaymentModel payment = new PaymentModel();
    payment.setCompanyId(companyId);
    payment.setDirection(PaymentDirection.DISBURSEMENT);
    payment.setAmount(paymentAmount);
    payment.setPaymentDate(request.paymentDate());
    payment.setMethod(request.method());
    payment.setReference(trimToNull(request.reference()));
    payment.setRefund(false);
    payment.setStatus(PaymentStatus.POSTED);
    payment.setCreatedBy(actorId);
    PaymentModel savedPayment = paymentRepository.save(payment);

    PaymentAllocationModel allocation = new PaymentAllocationModel();
    allocation.setCompanyId(companyId);
    allocation.setPayment(savedPayment);
    allocation.setPayableId(payable.getId());
    allocation.setAmount(paymentAmount);
    allocationRepository.save(allocation);

    BigDecimal newAllocated = money(payable.getAllocatedAmount().add(paymentAmount));
    BigDecimal newOutstanding = money(payable.getOriginalAmount().subtract(newAllocated));
    payable.setAllocatedAmount(newAllocated);
    payable.setOutstandingAmount(newOutstanding);
    payable.setStatus(
        newOutstanding.compareTo(ZERO) == 0 ? PayableStatus.PAID : PayableStatus.PARTIALLY_PAID);
    payable.setUpdatedBy(actorId);
    AccountPayableModel savedPayable = payableRepository.save(payable);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYMENT_POSTED,
        "PAYMENT",
        savedPayment.getId());

    List<PayablePaymentAllocationResponse> history =
        allocationRepository
            .findByCompanyIdAndPayableIdOrderByCreatedAtDesc(companyId, savedPayable.getId())
            .stream()
            .map(PayablePaymentAllocationResponse::from)
            .toList();
    return buildPayableResponse(savedPayable, history, today());
  }

  @Transactional
  public AccountPayableResponse cancelPayable(
      UUID companyId, UUID payableId, ReasonRequest request, UUID actorId) {
    AccountPayableModel payable =
        payableRepository
            .findByIdAndCompanyIdForUpdate(payableId, companyId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Account payable not found: " + payableId));

    if (payable.getStatus() != PayableStatus.OPEN
        || payable.getAllocatedAmount().compareTo(ZERO) > 0) {
      throw new BusinessRuleException("Only unpaid OPEN payables can be cancelled directly");
    }

    payable.setStatus(PayableStatus.CANCELLED);
    payable.setOutstandingAmount(ZERO);
    payable.setCancellationReason(request.reason().trim());
    payable.setCancelledAt(Instant.now(clock));
    payable.setCancelledBy(actorId);
    payable.setUpdatedBy(actorId);
    AccountPayableModel saved = payableRepository.save(payable);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.PAYABLE_CANCELLED,
        "ACCOUNT_PAYABLE",
        saved.getId());

    return buildPayableResponse(saved, List.of(), today());
  }

  // ---------------------------------------------------------------------------
  // Attachments (with file type, size, signature, and tenant access controls)
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<ExpenseAttachmentResponse> listAttachments(UUID companyId, UUID expenseId) {
    if (!expenseRepository.existsByIdAndCompanyId(expenseId, companyId)) {
      throw new ResourceNotFoundException("Expense not found: " + expenseId);
    }
    return attachmentRepository
        .findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(companyId, expenseId)
        .stream()
        .map(ExpenseAttachmentResponse::from)
        .toList();
  }

  @Transactional
  public ExpenseAttachmentResponse uploadAttachment(
      UUID companyId, UUID expenseId, MultipartFile file, UUID actorId) {
    ExpenseModel expense =
        expenseRepository
            .findByIdAndCompanyId(expenseId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + expenseId));
    if (expense.getStatus() == ExpenseStatus.CANCELLED) {
      throw new BusinessRuleException("Cannot upload attachments to a cancelled expense");
    }
    if (file == null || file.isEmpty()) {
      throw new InvalidRequestException("Attachment file must not be empty");
    }

    long maxSize = attachmentProperties.getMaxSizeBytes();
    if (file.getSize() > maxSize) {
      throw new InvalidRequestException(
          "Attachment exceeds maximum allowed size of " + maxSize + " bytes");
    }

    String contentType = normalizeContentType(file.getContentType());
    Set<String> allowedExtensions = ALLOWED_CONTENT_TYPES.get(contentType);
    if (allowedExtensions == null) {
      throw new InvalidRequestException("Unsupported attachment file type: " + contentType);
    }

    String sanitizedFilename = sanitizeFilename(file.getOriginalFilename());
    String extension = extractExtension(sanitizedFilename);
    if (extension == null || !allowedExtensions.contains(extension)) {
      throw new InvalidRequestException(
          "Attachment file extension does not match allowed type " + contentType);
    }

    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException ex) {
      throw new InvalidRequestException("Unable to read uploaded attachment");
    }

    if (content.length == 0 || content.length > maxSize) {
      throw new InvalidRequestException("Attachment file size is invalid");
    }

    validateFileSignature(contentType, content);

    String storageKey = UUID.randomUUID() + extension;
    attachmentStorage.store(companyId, storageKey, content);

    ExpenseAttachmentModel attachment = new ExpenseAttachmentModel();
    attachment.setCompanyId(companyId);
    attachment.setExpense(expense);
    attachment.setOriginalFilename(sanitizedFilename);
    attachment.setContentType(contentType);
    attachment.setFileSize(content.length);
    attachment.setStorageKey(storageKey);
    attachment.setUploadedBy(actorId);

    ExpenseAttachmentModel saved = attachmentRepository.save(attachment);
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_ATTACHMENT_UPLOADED,
        "EXPENSE_ATTACHMENT",
        saved.getId());
    return ExpenseAttachmentResponse.from(saved);
  }

  @Transactional(readOnly = true)
  public AttachmentDownload downloadAttachment(UUID companyId, UUID expenseId, UUID attachmentId) {
    ExpenseAttachmentModel attachment =
        attachmentRepository
            .findByIdAndExpenseIdAndCompanyId(attachmentId, expenseId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Attachment not found for expense: " + attachmentId));
    byte[] content = attachmentStorage.load(companyId, attachment.getStorageKey());
    return new AttachmentDownload(
        attachment.getOriginalFilename(),
        attachment.getContentType(),
        attachment.getFileSize(),
        content);
  }

  @Transactional
  public void deleteAttachment(UUID companyId, UUID expenseId, UUID attachmentId, UUID actorId) {
    ExpenseModel expense =
        expenseRepository
            .findByIdAndCompanyId(expenseId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + expenseId));
    if (expense.getStatus() == ExpenseStatus.CANCELLED) {
      throw new BusinessRuleException("Cannot delete attachments from a cancelled expense");
    }

    ExpenseAttachmentModel attachment =
        attachmentRepository
            .findByIdAndExpenseIdAndCompanyId(attachmentId, expenseId, companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Attachment not found for expense: " + attachmentId));

    attachmentRepository.delete(attachment);
    attachmentStorage.delete(companyId, attachment.getStorageKey());
    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.EXPENSE_ATTACHMENT_DELETED,
        "EXPENSE_ATTACHMENT",
        attachmentId);
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private Map<UUID, List<PayablePaymentAllocationResponse>> groupAllocationsByPayable(
      UUID companyId, List<UUID> payableIds) {
    if (payableIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<PayablePaymentAllocationResponse>> grouped = new LinkedHashMap<>();
    for (PaymentAllocationModel allocation :
        allocationRepository.findByCompanyIdAndPayableIdInOrderByCreatedAtDesc(
            companyId, payableIds)) {
      grouped
          .computeIfAbsent(allocation.getPayableId(), ignored -> new ArrayList<>())
          .add(PayablePaymentAllocationResponse.from(allocation));
    }
    return grouped;
  }

  private ExpenseResponse buildExpenseResponse(
      ExpenseModel expense,
      List<AccountPayableModel> payables,
      Map<UUID, List<PayablePaymentAllocationResponse>> allocationsByPayable,
      List<ExpenseAttachmentModel> attachments) {
    LocalDate today = today();
    BigDecimal allocated = ZERO;
    BigDecimal outstanding = ZERO;
    List<AccountPayableResponse> payableResponses = new ArrayList<>();

    for (AccountPayableModel payable : payables) {
      allocated = money(allocated.add(payable.getAllocatedAmount()));
      outstanding = money(outstanding.add(payable.getOutstandingAmount()));
      payableResponses.add(
          buildPayableResponse(
              payable, allocationsByPayable.getOrDefault(payable.getId(), List.of()), today));
    }

    List<ExpenseAttachmentResponse> attachmentResponses =
        attachments.stream().map(ExpenseAttachmentResponse::from).toList();

    UUID supplierId = expense.getSupplier() != null ? expense.getSupplier().getId() : null;
    String supplierName =
        expense.getSupplierName() != null
            ? expense.getSupplierName()
            : supplierDisplayName(expense.getSupplier());

    return new ExpenseResponse(
        expense.getId(),
        expense.getCategory().getId(),
        expense.getCategory().getName(),
        supplierId,
        supplierName,
        expense.getDescription(),
        expense.getAmount(),
        expense.getTotalAmount(),
        allocated,
        outstanding,
        expense.getIssueDate(),
        expense.getDueDate(),
        expense.isRecurring(),
        expense.getRecurrenceInterval(),
        expense.getRecurrenceOccurrences(),
        expense.getStatus(),
        expense.getNotes(),
        expense.getCancellationReason(),
        expense.getCancelledAt(),
        expense.getCancelledBy(),
        payableResponses,
        attachmentResponses,
        expense.getCreatedAt(),
        expense.getUpdatedAt());
  }

  private AccountPayableResponse buildPayableResponse(
      AccountPayableModel payable,
      List<PayablePaymentAllocationResponse> paymentHistory,
      LocalDate today) {
    boolean overdue = isOverdue(payable, today);
    PayableStatus effectiveStatus = overdue ? PayableStatus.OVERDUE : payable.getStatus();

    UUID supplierId = payable.getSupplier() != null ? payable.getSupplier().getId() : null;
    String supplierName =
        payable.getSupplierName() != null
            ? payable.getSupplierName()
            : supplierDisplayName(payable.getSupplier());

    return new AccountPayableResponse(
        payable.getId(),
        payable.getExpense().getId(),
        payable.getExpense().getDescription(),
        payable.getExpense().getCategory().getId(),
        payable.getExpense().getCategory().getName(),
        supplierId,
        supplierName,
        payable.getInstallmentNumber(),
        payable.getInstallmentCount(),
        payable.getOriginalAmount(),
        payable.getAllocatedAmount(),
        payable.getOutstandingAmount(),
        payable.getDueDate(),
        payable.getStatus(),
        effectiveStatus,
        overdue,
        payable.getCancellationReason(),
        payable.getCancelledAt(),
        payable.getCancelledBy(),
        paymentHistory,
        payable.getCreatedAt(),
        payable.getUpdatedAt());
  }

  private boolean isOverdue(AccountPayableModel payable, LocalDate today) {
    return (payable.getStatus() == PayableStatus.OPEN
            || payable.getStatus() == PayableStatus.PARTIALLY_PAID)
        && payable.getOutstandingAmount().compareTo(ZERO) > 0
        && payable.getDueDate().isBefore(today);
  }

  private String supplierDisplayName(SupplierModel supplier) {
    if (supplier == null) {
      return null;
    }
    if (supplier.getTradeName() != null && !supplier.getTradeName().isBlank()) {
      return supplier.getTradeName();
    }
    return supplier.getLegalName();
  }

  private LocalDate today() {
    return LocalDate.now(clock);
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

  private static String normalizeContentType(String contentType) {
    if (contentType == null) {
      return "";
    }
    int semicolon = contentType.indexOf(';');
    String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
    return base.trim().toLowerCase(Locale.ROOT);
  }

  private static String sanitizeFilename(String rawFilename) {
    if (rawFilename == null || rawFilename.isBlank()) {
      throw new InvalidRequestException("Attachment filename is required");
    }
    String basename = rawFilename.replace('\\', '/');
    int lastSlash = basename.lastIndexOf('/');
    if (lastSlash >= 0) {
      basename = basename.substring(lastSlash + 1);
    }
    String cleaned = basename.replaceAll("[\\p{Cntrl}\"<>|?*:]", "").trim();
    if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")) {
      throw new InvalidRequestException("Attachment filename is invalid");
    }
    return cleaned.length() > 255 ? cleaned.substring(cleaned.length() - 255) : cleaned;
  }

  private static String extractExtension(String filename) {
    int dotIndex = filename.lastIndexOf('.');
    if (dotIndex <= 0 || dotIndex == filename.length() - 1) {
      return null;
    }
    return filename.substring(dotIndex).toLowerCase(Locale.ROOT);
  }

  private static void validateFileSignature(String contentType, byte[] content) {
    boolean valid =
        switch (contentType) {
          case "application/pdf" ->
              content.length >= 5
                  && new String(content, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
          case "image/png" ->
              content.length >= 8
                  && (content[0] & 0xFF) == 0x89
                  && content[1] == 0x50
                  && content[2] == 0x4E
                  && content[3] == 0x47
                  && content[4] == 0x0D
                  && content[5] == 0x0A
                  && content[6] == 0x1A
                  && content[7] == 0x0A;
          case "image/jpeg" ->
              content.length >= 3
                  && (content[0] & 0xFF) == 0xFF
                  && (content[1] & 0xFF) == 0xD8
                  && (content[2] & 0xFF) == 0xFF;
          case "image/webp" ->
              content.length >= 12
                  && new String(content, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                  && new String(content, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
          case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
              content.length >= 4
                  && content[0] == 0x50
                  && content[1] == 0x4B
                  && content[2] == 0x03
                  && content[3] == 0x04;
          case "text/csv" -> !containsNullByte(content);
          default -> false;
        };

    if (!valid) {
      throw new InvalidRequestException(
          "Attachment file content does not match declared file type " + contentType);
    }
  }

  private static boolean containsNullByte(byte[] content) {
    for (byte b : content) {
      if (b == 0) {
        return true;
      }
    }
    return false;
  }
}
