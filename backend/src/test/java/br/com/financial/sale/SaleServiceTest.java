package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.customer.CustomerModel;
import br.com.financial.customer.CustomerRepository;
import br.com.financial.product.InventoryMovementModel;
import br.com.financial.product.InventoryMovementRepository;
import br.com.financial.product.ProductKind;
import br.com.financial.product.ProductModel;
import br.com.financial.product.ProductRepository;
import br.com.financial.shared.exceptions.BusinessRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SaleServiceTest {

  private final SaleRepository saleRepository = mock(SaleRepository.class);
  private final SaleItemRepository saleItemRepository = mock(SaleItemRepository.class);
  private final SaleInstallmentScheduleRepository scheduleRepository =
      mock(SaleInstallmentScheduleRepository.class);
  private final AccountReceivableRepository receivableRepository =
      mock(AccountReceivableRepository.class);
  private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
  private final PaymentAllocationRepository allocationRepository =
      mock(PaymentAllocationRepository.class);
  private final WriteOffRepository writeOffRepository = mock(WriteOffRepository.class);
  private final CustomerRepository customerRepository = mock(CustomerRepository.class);
  private final ProductRepository productRepository = mock(ProductRepository.class);
  private final InventoryMovementRepository movementRepository =
      mock(InventoryMovementRepository.class);
  private final AuditService auditService = mock(AuditService.class);

  private final SaleService saleService =
      new SaleService(
          saleRepository,
          saleItemRepository,
          scheduleRepository,
          receivableRepository,
          paymentRepository,
          allocationRepository,
          writeOffRepository,
          customerRepository,
          productRepository,
          movementRepository,
          auditService);

  private final UUID actorId = UUID.randomUUID();

  @Test
  void createsAndConfirmsSaleCalculatingTotalsInstallmentsAndDeductionsOnBackend() {
    UUID customerId = UUID.randomUUID();
    CustomerModel customer = activeCustomer(customerId);
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

    UUID productId = UUID.randomUUID();
    ProductModel product = activeProduct(productId, "10.0000", "50.0000");
    when(productRepository.findById(productId)).thenReturn(Optional.of(product));
    when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));
    when(productRepository.save(any(ProductModel.class))).thenAnswer(inv -> inv.getArgument(0));
    when(movementRepository.save(any(InventoryMovementModel.class)))
        .thenAnswer(
            inv -> {
              InventoryMovementModel m = inv.getArgument(0);
              return m;
            });

    UUID saleId = UUID.randomUUID();
    when(saleRepository.save(any(SaleModel.class)))
        .thenAnswer(
            inv -> {
              SaleModel s = inv.getArgument(0);
              if (s.getId() == null) {
                s.setId(saleId);
              }
              return s;
            });

    List<SaleItemModel> persistedItems = new ArrayList<>();
    when(saleItemRepository.save(any(SaleItemModel.class)))
        .thenAnswer(
            inv -> {
              SaleItemModel item = inv.getArgument(0);
              item.setId(UUID.randomUUID());
              persistedItems.add(item);
              return item;
            });
    when(saleItemRepository.findBySaleIdOrderByCreatedAtAsc(saleId)).thenReturn(persistedItems);

    List<SaleInstallmentScheduleModel> persistedSchedules = new ArrayList<>();
    when(scheduleRepository.save(any(SaleInstallmentScheduleModel.class)))
        .thenAnswer(
            inv -> {
              SaleInstallmentScheduleModel s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              persistedSchedules.add(s);
              return s;
            });
    when(scheduleRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId))
        .thenReturn(persistedSchedules);

    List<AccountReceivableModel> persistedReceivables = new ArrayList<>();
    when(receivableRepository.save(any(AccountReceivableModel.class)))
        .thenAnswer(
            inv -> {
              AccountReceivableModel r = inv.getArgument(0);
              r.setId(UUID.randomUUID());
              persistedReceivables.add(r);
              return r;
            });
    when(receivableRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId))
        .thenReturn(persistedReceivables);
    when(allocationRepository.findByReceivableSaleIdOrderByCreatedAtDesc(saleId))
        .thenReturn(List.of());
    when(writeOffRepository.findByReceivableSaleId(saleId)).thenReturn(List.of());

    LocalDate saleDate = LocalDate.now();
    SaleRequest request =
        new SaleRequest(
            customerId,
            saleDate,
            true,
            List.of(
                new SaleItemRequest(
                    productId, new BigDecimal("2.0000"), null, new BigDecimal("5.00"))),
            new BigDecimal("10.00"),
            new BigDecimal("15.00"),
            "3-installment sale",
            3,
            saleDate.plusDays(10),
            30,
            null);

    SaleResponse response = saleService.createSale(request, actorId);

    // 2 * 50.00 = 100.00 gross; item discount 5.00 => 95.00 net items; - 10.00 sale discount +
    // 15.00 charges = 100.00
    assertThat(response.subtotalAmount()).isEqualTo("100.00");
    assertThat(response.itemDiscountTotal()).isEqualTo("5.00");
    assertThat(response.saleDiscount()).isEqualTo("10.00");
    assertThat(response.additionalCharges()).isEqualTo("15.00");
    assertThat(response.totalAmount()).isEqualTo("100.00");
    assertThat(response.status()).isEqualTo(SaleStatus.PENDING);
    assertThat(response.receivables()).hasSize(3);
    assertThat(response.receivables().get(0).originalAmount()).isEqualTo("33.33");
    assertThat(response.receivables().get(1).originalAmount()).isEqualTo("33.33");
    assertThat(response.receivables().get(2).originalAmount()).isEqualTo("33.34");
    assertThat(product.getQuantityOnHand()).isEqualByComparingTo("8.0000");

    verify(auditService).record(actorId, AuditAction.SALE_CREATED, "SALE", saleId);
    verify(auditService).record(actorId, AuditAction.SALE_CONFIRMED, "SALE", saleId);
  }

  @Test
  void createsDraftSaleWithoutGeneratingReceivablesOrDeductingStockUntilConfirmed() {
    UUID customerId = UUID.randomUUID();
    CustomerModel customer = activeCustomer(customerId);
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

    UUID productId = UUID.randomUUID();
    ProductModel product = activeProduct(productId, "5.0000", "25.0000");
    when(productRepository.findById(productId)).thenReturn(Optional.of(product));

    UUID saleId = UUID.randomUUID();
    when(saleRepository.save(any(SaleModel.class)))
        .thenAnswer(
            inv -> {
              SaleModel s = inv.getArgument(0);
              s.setId(saleId);
              return s;
            });
    when(saleItemRepository.save(any(SaleItemModel.class))).thenAnswer(inv -> inv.getArgument(0));
    when(scheduleRepository.save(any(SaleInstallmentScheduleModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(saleItemRepository.findBySaleIdOrderByCreatedAtAsc(saleId)).thenReturn(List.of());
    when(scheduleRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId)).thenReturn(List.of());
    when(receivableRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId))
        .thenReturn(List.of());

    SaleRequest request =
        new SaleRequest(
            customerId,
            LocalDate.now(),
            false,
            List.of(new SaleItemRequest(productId, new BigDecimal("2.0000"), null, null)),
            null,
            null,
            "Draft only",
            1,
            null,
            null,
            null);

    SaleResponse response = saleService.createSale(request, actorId);

    assertThat(response.status()).isEqualTo(SaleStatus.DRAFT);
    assertThat(response.totalAmount()).isEqualTo("50.00");
    assertThat(product.getQuantityOnHand()).isEqualByComparingTo("5.0000");
    verify(receivableRepository, never()).save(any());
    verifyNoInteractions(movementRepository);
  }

  @Test
  void rejectsSaleForInactiveCustomer() {
    UUID customerId = UUID.randomUUID();
    CustomerModel inactiveCustomer = activeCustomer(customerId);
    inactiveCustomer.setActive(false);
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(inactiveCustomer));

    SaleRequest request =
        new SaleRequest(
            customerId,
            LocalDate.now(),
            true,
            List.of(
                new SaleItemRequest(
                    UUID.randomUUID(), new BigDecimal("1.0000"), new BigDecimal("10.00"), null)),
            null,
            null,
            null,
            1,
            null,
            null,
            null);

    assertThatThrownBy(() -> saleService.createSale(request, actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Cannot create sale for an inactive customer.");
    verifyNoInteractions(saleRepository, receivableRepository);
  }

  @Test
  void rejectsSaleWhenDiscountExceedsItemOrSaleTotal() {
    UUID customerId = UUID.randomUUID();
    when(customerRepository.findById(customerId))
        .thenReturn(Optional.of(activeCustomer(customerId)));

    UUID productId = UUID.randomUUID();
    when(productRepository.findById(productId))
        .thenReturn(Optional.of(activeProduct(productId, "10.0000", "20.0000")));

    SaleRequest excessiveSaleDiscount =
        new SaleRequest(
            customerId,
            LocalDate.now(),
            true,
            List.of(
                new SaleItemRequest(
                    productId, new BigDecimal("1.0000"), null, new BigDecimal("5.00"))),
            new BigDecimal("16.00"),
            null,
            null,
            1,
            null,
            null,
            null);

    assertThatThrownBy(() -> saleService.createSale(excessiveSaleDiscount, actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("Sale discount cannot exceed net items total");
    verifyNoInteractions(saleRepository, receivableRepository);
  }

  @Test
  void recordsPartialPaymentsPreservingHistoryAndUpdatesReceivableAndSaleStatuses() {
    UUID saleId = UUID.randomUUID();
    CustomerModel customer = activeCustomer(UUID.randomUUID());
    SaleModel sale = new SaleModel();
    sale.setId(saleId);
    sale.setCustomer(customer);
    sale.setSaleDate(LocalDate.now());
    sale.setStatus(SaleStatus.PENDING);
    sale.setSubtotalAmount(new BigDecimal("100.00"));
    sale.setItemDiscountTotal(new BigDecimal("0.00"));
    sale.setSaleDiscount(new BigDecimal("0.00"));
    sale.setAdditionalCharges(new BigDecimal("0.00"));
    sale.setTotalAmount(new BigDecimal("100.00"));

    UUID receivableId = UUID.randomUUID();
    AccountReceivableModel receivable = new AccountReceivableModel();
    receivable.setId(receivableId);
    receivable.setSale(sale);
    receivable.setCustomer(customer);
    receivable.setInstallmentNumber(1);
    receivable.setInstallmentCount(1);
    receivable.setOriginalAmount(new BigDecimal("100.00"));
    receivable.setAllocatedAmount(new BigDecimal("0.00"));
    receivable.setOutstandingAmount(new BigDecimal("100.00"));
    receivable.setDueDate(LocalDate.now().plusDays(15));
    receivable.setStatus(ReceivableStatus.OPEN);

    List<PaymentAllocationModel> allocations = new ArrayList<>();

    when(saleRepository.findByIdForUpdate(saleId)).thenReturn(Optional.of(sale));
    when(saleRepository.save(any(SaleModel.class))).thenAnswer(inv -> inv.getArgument(0));
    when(receivableRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId))
        .thenReturn(List.of(receivable));
    when(receivableRepository.findByIdForUpdate(receivableId)).thenReturn(Optional.of(receivable));
    when(receivableRepository.save(any(AccountReceivableModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(paymentRepository.save(any(PaymentModel.class)))
        .thenAnswer(
            inv -> {
              PaymentModel p = inv.getArgument(0);
              p.setId(UUID.randomUUID());
              return p;
            });
    when(allocationRepository.save(any(PaymentAllocationModel.class)))
        .thenAnswer(
            inv -> {
              PaymentAllocationModel a = inv.getArgument(0);
              a.setId(UUID.randomUUID());
              allocations.add(a);
              return a;
            });
    when(allocationRepository.findByReceivableSaleIdOrderByCreatedAtDesc(saleId))
        .thenReturn(allocations);
    when(writeOffRepository.findByReceivableSaleId(saleId)).thenReturn(List.of());
    when(saleItemRepository.findBySaleIdOrderByCreatedAtAsc(saleId)).thenReturn(List.of());
    when(scheduleRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId)).thenReturn(List.of());

    SaleResponse afterFirstPartial =
        saleService.recordSalePayment(
            saleId,
            new SalePaymentRequest(
                receivableId,
                new BigDecimal("40.00"),
                LocalDate.now(),
                PaymentMethod.PIX,
                "PIX-001"),
            actorId);

    assertThat(afterFirstPartial.status()).isEqualTo(SaleStatus.PARTIALLY_PAID);
    assertThat(afterFirstPartial.allocatedAmount()).isEqualTo("40.00");
    assertThat(afterFirstPartial.outstandingAmount()).isEqualTo("60.00");
    assertThat(afterFirstPartial.receivables().get(0).status())
        .isEqualTo(ReceivableStatus.PARTIALLY_PAID);
    assertThat(afterFirstPartial.receivables().get(0).paymentHistory()).hasSize(1);

    // Reject overpayment beyond remaining 60.00
    assertThatThrownBy(
            () ->
                saleService.recordSalePayment(
                    saleId,
                    new SalePaymentRequest(
                        receivableId,
                        new BigDecimal("60.01"),
                        LocalDate.now(),
                        PaymentMethod.PIX,
                        "PIX-OVER"),
                    actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("exceeds receivable outstanding balance");

    SaleResponse afterFinalPayment =
        saleService.recordSalePayment(
            saleId,
            new SalePaymentRequest(
                receivableId,
                new BigDecimal("60.00"),
                LocalDate.now(),
                PaymentMethod.BANK_TRANSFER,
                "TED-002"),
            actorId);

    assertThat(afterFinalPayment.status()).isEqualTo(SaleStatus.PAID);
    assertThat(afterFinalPayment.allocatedAmount()).isEqualTo("100.00");
    assertThat(afterFinalPayment.outstandingAmount()).isEqualTo("0.00");
    assertThat(afterFinalPayment.receivables().get(0).status()).isEqualTo(ReceivableStatus.PAID);
    assertThat(afterFinalPayment.receivables().get(0).paymentHistory()).hasSize(2);
  }

  @Test
  void derivesOverdueStatusAndPreventsInvalidReceivableTransitions() {
    UUID saleId = UUID.randomUUID();
    CustomerModel customer = activeCustomer(UUID.randomUUID());
    SaleModel sale = new SaleModel();
    sale.setId(saleId);
    sale.setCustomer(customer);
    sale.setSaleDate(LocalDate.now().minusDays(20));
    sale.setStatus(SaleStatus.PENDING);
    sale.setSubtotalAmount(new BigDecimal("80.00"));
    sale.setItemDiscountTotal(new BigDecimal("0.00"));
    sale.setSaleDiscount(new BigDecimal("0.00"));
    sale.setAdditionalCharges(new BigDecimal("0.00"));
    sale.setTotalAmount(new BigDecimal("80.00"));

    UUID receivableId = UUID.randomUUID();
    AccountReceivableModel receivable = new AccountReceivableModel();
    receivable.setId(receivableId);
    receivable.setSale(sale);
    receivable.setCustomer(customer);
    receivable.setInstallmentNumber(1);
    receivable.setInstallmentCount(1);
    receivable.setOriginalAmount(new BigDecimal("80.00"));
    receivable.setAllocatedAmount(new BigDecimal("0.00"));
    receivable.setOutstandingAmount(new BigDecimal("80.00"));
    receivable.setDueDate(LocalDate.now().minusDays(5));
    receivable.setStatus(ReceivableStatus.OPEN);

    when(receivableRepository.findWithSaleAndCustomerById(receivableId))
        .thenReturn(Optional.of(receivable));
    when(receivableRepository.findByIdForUpdate(receivableId)).thenReturn(Optional.of(receivable));
    when(receivableRepository.findBySaleIdOrderByInstallmentNumberAsc(saleId))
        .thenReturn(List.of(receivable));
    when(saleRepository.findByIdForUpdate(saleId)).thenReturn(Optional.of(sale));
    when(allocationRepository.findByReceivableIdOrderByCreatedAtDesc(receivableId))
        .thenReturn(List.of());
    when(writeOffRepository.findByReceivableId(receivableId)).thenReturn(Optional.empty());
    when(writeOffRepository.save(any(WriteOffModel.class)))
        .thenAnswer(
            inv -> {
              WriteOffModel w = inv.getArgument(0);
              w.setId(UUID.randomUUID());
              when(writeOffRepository.findByReceivableId(receivableId)).thenReturn(Optional.of(w));
              return w;
            });

    AccountReceivableResponse overdueView = saleService.getReceivableById(receivableId);
    assertThat(overdueView.persistedStatus()).isEqualTo(ReceivableStatus.OPEN);
    assertThat(overdueView.status()).isEqualTo(ReceivableStatus.OVERDUE);
    assertThat(overdueView.overdue()).isTrue();

    AccountReceivableResponse writtenOffView =
        saleService.writeOffReceivable(
            receivableId, new ReasonRequest("Uncollectible balance"), actorId);
    assertThat(writtenOffView.status()).isEqualTo(ReceivableStatus.WRITTEN_OFF);
    assertThat(writtenOffView.outstandingAmount()).isEqualTo("0.00");
    assertThat(writtenOffView.writeOff()).isNotNull();
    assertThat(writtenOffView.writeOff().isWriteOff()).isTrue();
    verify(auditService)
        .record(
            eq(actorId),
            eq(AuditAction.RECEIVABLE_WRITTEN_OFF),
            eq("RECEIVABLE"),
            eq(receivableId));

    // Cannot cancel or write off again once WRITTEN_OFF
    assertThatThrownBy(
            () ->
                saleService.cancelReceivable(
                    receivableId, new ReasonRequest("Try cancel after write-off"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("Invalid receivable state transition");

    assertThatThrownBy(
            () ->
                saleService.writeOffReceivable(
                    receivableId, new ReasonRequest("Try second write-off"), actorId))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessageContaining("Invalid receivable state transition");
  }

  private CustomerModel activeCustomer(UUID id) {
    CustomerModel customer = new CustomerModel();
    customer.setId(id);
    customer.setColaborador("Cliente Teste");
    customer.setCpf("52998224725");
    customer.setActive(true);
    return customer;
  }

  private ProductModel activeProduct(UUID id, String quantityOnHand, String unitPrice) {
    ProductModel product = new ProductModel();
    product.setId(id);
    product.setKind(ProductKind.PRODUCT);
    product.setCode("PRD-01");
    product.setDescription("Produto Fisico");
    product.setUnit("UN");
    product.setQuantityOnHand(new BigDecimal(quantityOnHand));
    product.setUnitPrice(new BigDecimal(unitPrice));
    product.setActive(true);
    return product;
  }
}
