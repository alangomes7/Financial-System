package br.com.financial.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.sale.PaymentAllocationModel;
import br.com.financial.sale.PaymentAllocationRepository;
import br.com.financial.sale.PaymentDirection;
import br.com.financial.sale.PaymentMethod;
import br.com.financial.sale.PaymentModel;
import br.com.financial.sale.PaymentRepository;
import br.com.financial.sale.ReasonRequest;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.supplier.SupplierModel;
import br.com.financial.supplier.SupplierRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ExpenseServiceTest {

  private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-11-26T15:00:00Z"), BUSINESS_ZONE);

  private final ExpenseCategoryRepository categoryRepository =
      mock(ExpenseCategoryRepository.class);
  private final ExpenseRepository expenseRepository = mock(ExpenseRepository.class);
  private final AccountPayableRepository payableRepository = mock(AccountPayableRepository.class);
  private final ExpenseAttachmentRepository attachmentRepository =
      mock(ExpenseAttachmentRepository.class);
  private final SupplierRepository supplierRepository = mock(SupplierRepository.class);
  private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
  private final PaymentAllocationRepository allocationRepository =
      mock(PaymentAllocationRepository.class);
  private final AttachmentStorage attachmentStorage = mock(AttachmentStorage.class);
  private final AttachmentProperties attachmentProperties = new AttachmentProperties();
  private final AuditService auditService = mock(AuditService.class);

  private ExpenseService expenseService;
  private final UUID companyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    attachmentProperties.setMaxSizeBytes(1024 * 1024);
    expenseService =
        new ExpenseService(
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
            FIXED_CLOCK);
  }

  @Test
  void createsOneTimeExpenseAndLinkedOpenPayable() {
    UUID categoryId = UUID.randomUUID();
    UUID supplierId = UUID.randomUUID();
    ExpenseCategoryModel category = activeCategory(categoryId, "Aluguel");
    SupplierModel supplier = activeSupplier(supplierId, "Imobiliária Central Ltda");

    when(categoryRepository.findByIdAndCompanyId(categoryId, companyId))
        .thenReturn(Optional.of(category));
    when(supplierRepository.findByIdAndCompanyId(supplierId, companyId))
        .thenReturn(Optional.of(supplier));
    when(expenseRepository.save(any(ExpenseModel.class)))
        .thenAnswer(
            inv -> {
              ExpenseModel e = inv.getArgument(0);
              if (e.getId() == null) {
                e.setId(UUID.randomUUID());
              }
              return e;
            });
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(
            inv -> {
              AccountPayableModel p = inv.getArgument(0);
              if (p.getId() == null) {
                p.setId(UUID.randomUUID());
              }
              return p;
            });

    ExpenseCreateRequest request =
        new ExpenseCreateRequest(
            categoryId,
            supplierId,
            null,
            "Aluguel sala comercial",
            new BigDecimal("2500.00"),
            LocalDate.of(2026, 11, 20),
            LocalDate.of(2026, 12, 5),
            false,
            null,
            null,
            "Contrato 2026");

    ExpenseResponse response = expenseService.createExpense(companyId, request, actorId);

    assertThat(response.categoryName()).isEqualTo("Aluguel");
    assertThat(response.supplierName()).isEqualTo("Imobiliária Central Ltda");
    assertThat(response.amount()).isEqualByComparingTo("2500.00");
    assertThat(response.totalAmount()).isEqualByComparingTo("2500.00");
    assertThat(response.outstandingAmount()).isEqualByComparingTo("2500.00");
    assertThat(response.recurring()).isFalse();
    assertThat(response.status()).isEqualTo(ExpenseStatus.POSTED);
    assertThat(response.payables()).hasSize(1);
    assertThat(response.payables().get(0).status()).isEqualTo(PayableStatus.OPEN);
    assertThat(response.payables().get(0).dueDate()).isEqualTo(LocalDate.of(2026, 12, 5));

    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            eq(AccountType.COMPANY),
            eq(AuditAction.EXPENSE_CREATED),
            eq("EXPENSE"),
            any());
    verify(auditService)
        .record(
            eq(companyId),
            eq(actorId),
            eq(AccountType.COMPANY),
            eq(AuditAction.PAYABLE_CREATED),
            eq("ACCOUNT_PAYABLE"),
            any());
  }

  @Test
  void createsRecurringExpenseWithMultipleScheduledPayables() {
    UUID categoryId = UUID.randomUUID();
    UUID supplierId = UUID.randomUUID();
    when(categoryRepository.findByIdAndCompanyId(categoryId, companyId))
        .thenReturn(Optional.of(activeCategory(categoryId, "Internet e Telefonia")));
    when(supplierRepository.findByIdAndCompanyId(supplierId, companyId))
        .thenReturn(Optional.of(activeSupplier(supplierId, "Fibra Sul Telecom")));
    when(expenseRepository.save(any(ExpenseModel.class)))
        .thenAnswer(
            inv -> {
              ExpenseModel e = inv.getArgument(0);
              e.setId(UUID.randomUUID());
              return e;
            });
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(
            inv -> {
              AccountPayableModel p = inv.getArgument(0);
              p.setId(UUID.randomUUID());
              return p;
            });

    ExpenseCreateRequest request =
        new ExpenseCreateRequest(
            categoryId,
            supplierId,
            null,
            "Link dedicado mensal",
            new BigDecimal("350.00"),
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 10),
            true,
            RecurrenceInterval.MONTHLY,
            3,
            null);

    ExpenseResponse response = expenseService.createExpense(companyId, request, actorId);

    assertThat(response.recurring()).isTrue();
    assertThat(response.totalAmount()).isEqualByComparingTo("1050.00");
    assertThat(response.payables()).hasSize(3);
    assertThat(response.payables().get(0).dueDate()).isEqualTo(LocalDate.of(2026, 11, 10));
    assertThat(response.payables().get(0).overdue()).isTrue();
    assertThat(response.payables().get(0).status()).isEqualTo(PayableStatus.OVERDUE);
    assertThat(response.payables().get(1).dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    assertThat(response.payables().get(1).status()).isEqualTo(PayableStatus.OPEN);
    assertThat(response.payables().get(2).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
  }

  @Test
  void createsExpenseWithoutSupplierIdUsingOptionalSupplierName() {
    UUID categoryId = UUID.randomUUID();
    when(categoryRepository.findByIdAndCompanyId(categoryId, companyId))
        .thenReturn(Optional.of(activeCategory(categoryId, "Energia")));
    when(expenseRepository.save(any(ExpenseModel.class)))
        .thenAnswer(
            inv -> {
              ExpenseModel e = inv.getArgument(0);
              e.setId(UUID.randomUUID());
              return e;
            });
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(
            inv -> {
              AccountPayableModel p = inv.getArgument(0);
              p.setId(UUID.randomUUID());
              return p;
            });

    ExpenseResponse withName =
        expenseService.createExpense(
            companyId,
            new ExpenseCreateRequest(
                categoryId,
                null,
                "Energisa",
                "Conta de luz",
                new BigDecimal("300.00"),
                LocalDate.of(2026, 11, 20),
                LocalDate.of(2026, 12, 5),
                false,
                null,
                null,
                null),
            actorId);

    assertThat(withName.supplierId()).isNull();
    assertThat(withName.supplierName()).isEqualTo("Energisa");
    assertThat(withName.payables().get(0).supplierId()).isNull();
    assertThat(withName.payables().get(0).supplierName()).isEqualTo("Energisa");

    ExpenseResponse withoutSupplier =
        expenseService.createExpense(
            companyId,
            new ExpenseCreateRequest(
                categoryId,
                null,
                "   ",
                "Despesa avulsa",
                new BigDecimal("120.00"),
                LocalDate.of(2026, 11, 20),
                LocalDate.of(2026, 12, 5),
                false,
                null,
                null,
                null),
            actorId);

    assertThat(withoutSupplier.supplierId()).isNull();
    assertThat(withoutSupplier.supplierName()).isNull();
    verify(supplierRepository, never()).findByIdAndCompanyId(any(), any());
  }

  @Test
  void registersPartialAndFullPaymentsAndRejectsOverpayment() {
    AccountPayableModel payable = openPayable(new BigDecimal("1000.00"), LocalDate.of(2026, 12, 1));
    UUID payableId = payable.getId();

    List<PaymentAllocationModel> allocations = new ArrayList<>();
    when(payableRepository.findByIdAndCompanyIdForUpdate(payableId, companyId))
        .thenReturn(Optional.of(payable));
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(paymentRepository.save(any(PaymentModel.class)))
        .thenAnswer(
            inv -> {
              PaymentModel p = inv.getArgument(0);
              p.setId(UUID.randomUUID());
              assertThat(p.getDirection()).isEqualTo(PaymentDirection.DISBURSEMENT);
              return p;
            });
    when(allocationRepository.save(any(PaymentAllocationModel.class)))
        .thenAnswer(
            inv -> {
              PaymentAllocationModel a = inv.getArgument(0);
              a.setId(UUID.randomUUID());
              allocations.add(0, a);
              return a;
            });
    when(allocationRepository.findByCompanyIdAndPayableIdOrderByCreatedAtDesc(companyId, payableId))
        .thenAnswer(inv -> List.copyOf(allocations));

    AccountPayableResponse afterPartial =
        expenseService.recordPayablePayment(
            companyId,
            payableId,
            new PayablePaymentRequest(
                new BigDecimal("400.00"), LocalDate.of(2026, 11, 26), PaymentMethod.PIX, "PIX-01"),
            actorId);

    assertThat(afterPartial.status()).isEqualTo(PayableStatus.PARTIALLY_PAID);
    assertThat(afterPartial.allocatedAmount()).isEqualByComparingTo("400.00");
    assertThat(afterPartial.outstandingAmount()).isEqualByComparingTo("600.00");
    assertThat(afterPartial.paymentHistory()).hasSize(1);

    assertThatThrownBy(
            () ->
                expenseService.recordPayablePayment(
                    companyId,
                    payableId,
                    new PayablePaymentRequest(
                        new BigDecimal("600.01"),
                        LocalDate.of(2026, 11, 26),
                        PaymentMethod.PIX,
                        "PIX-OVER"),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("exceeds");

    AccountPayableResponse afterFinal =
        expenseService.recordPayablePayment(
            companyId,
            payableId,
            new PayablePaymentRequest(
                new BigDecimal("600.00"),
                LocalDate.of(2026, 11, 26),
                PaymentMethod.BANK_TRANSFER,
                "TED-02"),
            actorId);

    assertThat(afterFinal.status()).isEqualTo(PayableStatus.PAID);
    assertThat(afterFinal.allocatedAmount()).isEqualByComparingTo("1000.00");
    assertThat(afterFinal.outstandingAmount()).isEqualByComparingTo("0.00");
    assertThat(afterFinal.paymentHistory()).hasSize(2);
  }

  @Test
  void cancelsUnpaidExpensePreservingHistoryAndBlocksCancellingPaidExpense() {
    AccountPayableModel payable = openPayable(new BigDecimal("500.00"), LocalDate.of(2026, 12, 10));
    ExpenseModel expense = payable.getExpense();
    UUID expenseId = expense.getId();

    when(expenseRepository.findWithDetailsByIdAndCompanyId(expenseId, companyId))
        .thenReturn(Optional.of(expense));
    when(payableRepository.findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
            companyId, expenseId))
        .thenReturn(List.of(payable));
    when(payableRepository.save(any(AccountPayableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(expenseRepository.save(any(ExpenseModel.class))).thenAnswer(inv -> inv.getArgument(0));
    when(attachmentRepository.findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(companyId, expenseId))
        .thenReturn(List.of());

    ExpenseResponse cancelled =
        expenseService.cancelExpense(
            companyId, expenseId, new ReasonRequest("Duplicidade no lançamento"), actorId);

    assertThat(cancelled.status()).isEqualTo(ExpenseStatus.CANCELLED);
    assertThat(cancelled.cancellationReason()).isEqualTo("Duplicidade no lançamento");
    assertThat(cancelled.cancelledAt()).isNotNull();
    assertThat(cancelled.payables().get(0).status()).isEqualTo(PayableStatus.CANCELLED);
    assertThat(cancelled.payables().get(0).outstandingAmount()).isEqualByComparingTo("0.00");

    AccountPayableModel paidPayable =
        openPayable(new BigDecimal("300.00"), LocalDate.of(2026, 12, 10));
    paidPayable.setAllocatedAmount(new BigDecimal("100.00"));
    paidPayable.setOutstandingAmount(new BigDecimal("200.00"));
    paidPayable.setStatus(PayableStatus.PARTIALLY_PAID);
    UUID paidExpenseId = paidPayable.getExpense().getId();

    when(expenseRepository.findWithDetailsByIdAndCompanyId(paidExpenseId, companyId))
        .thenReturn(Optional.of(paidPayable.getExpense()));
    when(payableRepository.findByCompanyIdAndExpenseIdOrderByInstallmentNumberAsc(
            companyId, paidExpenseId))
        .thenReturn(List.of(paidPayable));

    assertThatThrownBy(
            () ->
                expenseService.cancelExpense(
                    companyId, paidExpenseId, new ReasonRequest("Erro"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("paid, partially paid");
  }

  @Test
  void validatesAttachmentTypeSignatureSizeAndTenantOwnership() {
    AccountPayableModel payable = openPayable(new BigDecimal("200.00"), LocalDate.of(2026, 12, 10));
    ExpenseModel expense = payable.getExpense();
    UUID expenseId = expense.getId();

    when(expenseRepository.findByIdAndCompanyId(expenseId, companyId))
        .thenReturn(Optional.of(expense));
    when(attachmentRepository.save(any(ExpenseAttachmentModel.class)))
        .thenAnswer(
            inv -> {
              ExpenseAttachmentModel m = inv.getArgument(0);
              m.setId(UUID.randomUUID());
              return m;
            });

    MockMultipartFile exeFile =
        new MockMultipartFile(
            "file", "malware.exe", "application/octet-stream", new byte[] {0x4D, 0x5A, 0x00});
    assertThatThrownBy(
            () -> expenseService.uploadAttachment(companyId, expenseId, exeFile, actorId))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessageContaining("Unsupported attachment file type");

    MockMultipartFile fakePdf =
        new MockMultipartFile(
            "file",
            "nota.pdf",
            "application/pdf",
            "not-a-real-pdf".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(
            () -> expenseService.uploadAttachment(companyId, expenseId, fakePdf, actorId))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessageContaining("does not match declared file type");

    attachmentProperties.setMaxSizeBytes(10);
    byte[] validPdfBytes = "%PDF-1.7\n1234567890".getBytes(StandardCharsets.US_ASCII);
    MockMultipartFile oversizedPdf =
        new MockMultipartFile("file", "nota.pdf", "application/pdf", validPdfBytes);
    assertThatThrownBy(
            () -> expenseService.uploadAttachment(companyId, expenseId, oversizedPdf, actorId))
        .isInstanceOf(InvalidRequestException.class)
        .hasMessageContaining("exceeds maximum allowed size");

    attachmentProperties.setMaxSizeBytes(1024 * 1024);
    MockMultipartFile validPdf =
        new MockMultipartFile("file", "../sub/fatura-11.pdf", "application/pdf", validPdfBytes);
    ExpenseAttachmentResponse uploaded =
        expenseService.uploadAttachment(companyId, expenseId, validPdf, actorId);

    assertThat(uploaded.originalFilename()).isEqualTo("fatura-11.pdf");
    assertThat(uploaded.contentType()).isEqualTo("application/pdf");
    assertThat(uploaded.fileSize()).isEqualTo(validPdfBytes.length);
    verify(attachmentStorage).store(eq(companyId), any(), eq(validPdfBytes));

    UUID otherCompanyId = UUID.randomUUID();
    when(attachmentRepository.findByIdAndExpenseIdAndCompanyId(
            uploaded.id(), expenseId, otherCompanyId))
        .thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> expenseService.downloadAttachment(otherCompanyId, expenseId, uploaded.id()))
        .isInstanceOf(ResourceNotFoundException.class);
    verify(attachmentStorage, never()).load(any(), any());
  }

  private ExpenseCategoryModel activeCategory(UUID id, String name) {
    ExpenseCategoryModel category = new ExpenseCategoryModel();
    category.setId(id);
    category.setCompanyId(companyId);
    category.setName(name);
    category.setActive(true);
    return category;
  }

  private SupplierModel activeSupplier(UUID id, String legalName) {
    SupplierModel supplier = new SupplierModel();
    supplier.setId(id);
    supplier.setCompanyId(companyId);
    supplier.setLegalName(legalName);
    supplier.setActive(true);
    return supplier;
  }

  private AccountPayableModel openPayable(BigDecimal amount, LocalDate dueDate) {
    ExpenseCategoryModel category = activeCategory(UUID.randomUUID(), "Fornecedores");
    SupplierModel supplier = activeSupplier(UUID.randomUUID(), "Fornecedor Alpha");

    ExpenseModel expense = new ExpenseModel();
    expense.setId(UUID.randomUUID());
    expense.setCompanyId(companyId);
    expense.setCategory(category);
    expense.setSupplier(supplier);
    expense.setDescription("Compra de insumos");
    expense.setAmount(amount);
    expense.setTotalAmount(amount);
    expense.setIssueDate(LocalDate.of(2026, 11, 20));
    expense.setDueDate(dueDate);
    expense.setStatus(ExpenseStatus.POSTED);

    AccountPayableModel payable = new AccountPayableModel();
    payable.setId(UUID.randomUUID());
    payable.setCompanyId(companyId);
    payable.setExpense(expense);
    payable.setSupplier(supplier);
    payable.setInstallmentNumber(1);
    payable.setInstallmentCount(1);
    payable.setOriginalAmount(amount);
    payable.setAllocatedAmount(new BigDecimal("0.00"));
    payable.setOutstandingAmount(amount);
    payable.setDueDate(dueDate);
    payable.setStatus(PayableStatus.OPEN);
    return payable;
  }
}
