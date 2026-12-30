import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { en } from "../src/lib/translations/en.ts";
import { ptBR } from "../src/lib/translations/pt-BR.ts";
import {
  buildPayableTargetFromUpcomingItem,
  buildUpcomingPaymentsQueryParams,
  createDefaultUpcomingPaymentsFilter,
  createUpcomingPaymentsController,
  filterAndSortUpcomingPayments,
  formatInstallmentProgress,
  formatUpcomingSaleReference,
  getUpcomingPaymentStatusTone,
  getUpcomingPaymentViewState,
  hasActiveUpcomingPaymentFilters,
  isOverdueRowHighlighted,
} from "../src/lib/upcoming-payments.ts";

const sampleItems = [
  {
    installmentId: "inst-overdue",
    saleId: "sale-1",
    saleNumber: 1,
    saleName: "Venda Canário",
    saleStatus: "SALLE",
    saleOrigin: "SALLE",
    customerId: "cust-maria",
    customerName: "Maria Silva",
    customerWhatsapp: "(11) 99999-0001",
    installmentNumber: 1,
    totalInstallments: 3,
    dueDate: "2026-12-10",
    originalAmount: 120,
    amount: 100.1,
    paidAmount: 33.37,
    outstandingBalance: 66.73,
    installmentStatus: "PARTIALLY_PAID",
    paymentStatus: "OVERDUE",
    overdue: true,
    dueToday: false,
    partiallyPaid: true,
    daysOverdue: 5,
  },
  {
    installmentId: "inst-today",
    saleId: "sale-1",
    saleNumber: 1,
    saleName: "Venda Canário",
    saleStatus: "SALLE",
    saleOrigin: "SALLE",
    customerId: "cust-maria",
    customerName: "Maria Silva",
    customerWhatsapp: "(11) 99999-0001",
    installmentNumber: 2,
    totalInstallments: 3,
    dueDate: "2026-12-15",
    originalAmount: 100,
    amount: 100,
    paidAmount: 0,
    outstandingBalance: 100,
    installmentStatus: "PENDING",
    paymentStatus: "DUE_TODAY",
    overdue: false,
    dueToday: true,
    partiallyPaid: false,
    daysOverdue: 0,
  },
  {
    installmentId: "inst-upcoming",
    saleId: "sale-2",
    saleNumber: 12,
    saleName: "Reserva Arara",
    saleStatus: "CONFIRMED",
    saleOrigin: "RESERVATION",
    customerId: "cust-joao",
    customerName: "João Souza",
    customerWhatsapp: null,
    installmentNumber: 1,
    totalInstallments: 2,
    dueDate: "2026-12-25",
    originalAmount: 200,
    amount: 200,
    paidAmount: 50,
    outstandingBalance: 150,
    installmentStatus: "PARTIALLY_PAID",
    paymentStatus: "PARTIALLY_PAID",
    overdue: false,
    dueToday: false,
    partiallyPaid: true,
    daysOverdue: 0,
  },
  {
    installmentId: "inst-paid",
    saleId: "sale-2",
    saleNumber: 12,
    saleName: "Reserva Arara",
    saleStatus: "CONFIRMED",
    saleOrigin: "RESERVATION",
    customerId: "cust-joao",
    customerName: "João Souza",
    customerWhatsapp: null,
    installmentNumber: 2,
    totalInstallments: 2,
    dueDate: "2026-12-01",
    originalAmount: 200,
    amount: 200,
    paidAmount: 200,
    outstandingBalance: 0,
    installmentStatus: "PAID",
    paymentStatus: "PAID",
    overdue: false,
    dueToday: false,
    partiallyPaid: false,
    daysOverdue: 0,
  },
];

test("upcoming payment status tones and pt-BR/en labels cover all 5 statuses", () => {
  assert.equal(getUpcomingPaymentStatusTone("UPCOMING"), "neutral");
  assert.equal(getUpcomingPaymentStatusTone("DUE_TODAY"), "warning");
  assert.equal(getUpcomingPaymentStatusTone("OVERDUE"), "danger");
  assert.equal(getUpcomingPaymentStatusTone("PARTIALLY_PAID"), "info");
  assert.equal(getUpcomingPaymentStatusTone("PAID"), "success");

  assert.deepEqual(ptBR.enums.upcomingPaymentStatus, {
    UPCOMING: "A vencer",
    DUE_TODAY: "Vence hoje",
    OVERDUE: "Vencido",
    PARTIALLY_PAID: "Parcialmente pago",
    PAID: "Pago",
  });
  assert.deepEqual(en.enums.upcomingPaymentStatus, {
    UPCOMING: "Upcoming",
    DUE_TODAY: "Due today",
    OVERDUE: "Overdue",
    PARTIALLY_PAID: "Partially paid",
    PAID: "Paid",
  });
});

test("formatting helpers, overdue highlighting, and query params behave accurately", () => {
  assert.deepEqual(formatUpcomingSaleReference(sampleItems[0], "pt-BR"), {
    primaryRef: "Venda #001",
    secondaryName: "Venda Canário",
  });
  assert.deepEqual(formatUpcomingSaleReference(sampleItems[2], "pt-BR"), {
    primaryRef: "Reserva #012",
    secondaryName: "Reserva Arara",
  });
  assert.equal(formatInstallmentProgress(1, 3), "1/3");
  assert.equal(formatInstallmentProgress(2, null), "#2");

  assert.equal(isOverdueRowHighlighted(sampleItems[0]), true);
  assert.equal(isOverdueRowHighlighted(sampleItems[1]), false);
  assert.equal(isOverdueRowHighlighted(sampleItems[2]), false);

  const params = buildUpcomingPaymentsQueryParams(
    createDefaultUpcomingPaymentsFilter({
      customerId: "cust-maria",
      status: "OVERDUE",
      search: "  #001  ",
      sortDir: "desc",
      page: 2,
      size: 20,
    })
  );
  assert.deepEqual(params, {
    customerId: "cust-maria",
    status: "OVERDUE",
    search: "#001",
    sortDir: "desc",
    page: 2,
    size: 20,
  });

  assert.equal(
    hasActiveUpcomingPaymentFilters(createDefaultUpcomingPaymentsFilter({ customerId: "c1" })),
    true
  );
  assert.equal(
    hasActiveUpcomingPaymentFilters(createDefaultUpcomingPaymentsFilter({ customerId: "c1" }), "c1"),
    false
  );
});

test("filterAndSortUpcomingPayments filters by customer, status, search, and sorts by due date", () => {
  // Excludes fully paid by default and sorts nearest due date first
  const defaultList = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "",
    status: "",
    search: "",
    sortDir: "asc",
  });
  assert.deepEqual(
    defaultList.map((i) => i.installmentId),
    ["inst-overdue", "inst-today", "inst-upcoming"]
  );

  // Sort descending
  const descList = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "",
    status: "",
    search: "",
    sortDir: "desc",
  });
  assert.deepEqual(
    descList.map((i) => i.installmentId),
    ["inst-upcoming", "inst-today", "inst-overdue"]
  );

  // Customer filter
  const mariaOnly = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "cust-maria",
    status: "",
    search: "",
    sortDir: "asc",
  });
  assert.deepEqual(
    mariaOnly.map((i) => i.installmentId),
    ["inst-overdue", "inst-today"]
  );

  // Status filter (partially paid includes partially paid + overdue)
  const partialOnly = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "",
    status: "PARTIALLY_PAID",
    search: "",
    sortDir: "asc",
  });
  assert.deepEqual(
    partialOnly.map((i) => i.installmentId),
    ["inst-overdue", "inst-upcoming"]
  );

  // Search by customer name and sale reference
  const byName = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "",
    status: "",
    search: "joão",
    sortDir: "asc",
  });
  assert.deepEqual(byName.map((i) => i.installmentId), ["inst-upcoming"]);

  const byRef = filterAndSortUpcomingPayments(sampleItems, {
    customerId: "",
    status: "",
    search: "reserva #012",
    sortDir: "asc",
  });
  assert.deepEqual(byRef.map((i) => i.installmentId), ["inst-upcoming"]);
});

test("view states and payable target mapping work correctly", () => {
  assert.equal(getUpcomingPaymentViewState({ loading: true, error: null, itemCount: 0 }), "loading");
  assert.equal(getUpcomingPaymentViewState({ loading: false, error: "Erro", itemCount: 0 }), "error");
  assert.equal(getUpcomingPaymentViewState({ loading: false, error: null, itemCount: 0 }), "empty");
  assert.equal(getUpcomingPaymentViewState({ loading: false, error: null, itemCount: 2 }), "ready");

  const target = buildPayableTargetFromUpcomingItem(sampleItems[0], "pt-BR");
  assert.deepEqual(target, {
    saleId: "sale-1",
    installmentId: "inst-overdue",
    installmentNumber: 1,
    installmentLabel: "Venda #001 — Parcela 1/3",
    outstandingBalance: 66.73,
    customerName: "Maria Silva",
  });
});

test("controller manages filtering, page resets, errors, retry, and post-payment refresh", async () => {
  const calls = [];
  let shouldFail = false;
  let outstandingCount = 3;

  const controller = createUpcomingPaymentsController(async (params) => {
    calls.push(params);
    if (shouldFail) {
      throw new Error("Falha de rede");
    }
    const items = sampleItems.slice(0, outstandingCount);
    return {
      items,
      page: params.page,
      size: params.size,
      totalElements: items.length,
      totalPages: items.length === 0 ? 0 : Math.ceil(items.length / params.size),
      totalOutstandingAmount: 316.73,
      overdueCount: 1,
      dueTodayCount: 1,
      upcomingCount: 0,
      partiallyPaidCount: 2,
    };
  });

  const initial = await controller.load();
  assert.equal(initial.loading, false);
  assert.equal(initial.error, null);
  assert.equal(initial.data?.items.length, 3);

  await controller.setPage(2);
  assert.equal(controller.getState().filters.page, 2);

  await controller.setCustomerId("cust-maria");
  assert.equal(controller.getState().filters.page, 0);
  assert.equal(calls.at(-1).customerId, "cust-maria");

  await controller.setStatus("OVERDUE");
  assert.equal(controller.getState().filters.page, 0);
  assert.equal(calls.at(-1).status, "OVERDUE");

  await controller.setSearch("Venda #001");
  assert.equal(calls.at(-1).search, "Venda #001");

  await controller.toggleSortDir();
  assert.equal(calls.at(-1).sortDir, "desc");

  shouldFail = true;
  const failed = await controller.refresh();
  assert.equal(failed.error, "Falha de rede");
  assert.equal(failed.loading, false);

  // Simulate payment registered and retry/refresh
  shouldFail = false;
  outstandingCount = 2;
  const refreshed = await controller.refresh();
  assert.equal(refreshed.error, null);
  assert.equal(refreshed.data?.items.length, 2);
});

test("UpcomingPaymentsTable component integrates responsive UI, WhatsApp blank button, and payment refresh", () => {
  const tableSrc = fs.readFileSync(
    path.resolve("src/components/payments/UpcomingPaymentsTable.tsx"),
    "utf8"
  );
  const dashboardSrc = fs.readFileSync(
    path.resolve("src/app/dashboard/page.tsx"),
    "utf8"
  );
  const installmentsSrc = fs.readFileSync(
    path.resolve("src/app/installments/page.tsx"),
    "utf8"
  );

  // API & modal integration
  assert.equal(tableSrc.includes("installmentsApi.upcoming("), true);
  assert.equal(tableSrc.includes("<RegisterPaymentModal"), true);
  assert.equal(tableSrc.includes("<CustomerWhatsAppButton"), true);
  assert.equal(tableSrc.includes("buildWhatsAppDocumentMessage"), false);
  assert.equal(tableSrc.includes("onSuccess={handlePaymentSuccess}"), true);
  assert.equal(tableSrc.includes("onPaymentRegistered?.()"), true);

  // Responsive desktop table + mobile card layout
  assert.equal(tableSrc.includes("hidden overflow-hidden rounded-xl border border-slate-200 md:block"), true);
  assert.equal(tableSrc.includes("space-y-3 md:hidden"), true);

  // Required columns & states
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.customer"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.saleRef"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.installment"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.dueDate"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.originalAmount"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.paidAmount"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.remainingAmount"), true);
  assert.equal(tableSrc.includes("t.upcomingPayments.columns.status"), true);
  assert.equal(tableSrc.includes('category="upcomingPaymentStatus"'), true);
  assert.equal(tableSrc.includes("<LoadingSkeleton"), true);
  assert.equal(tableSrc.includes("<EmptyState"), true);
  assert.equal(tableSrc.includes('role="alert"'), true);
  assert.equal(tableSrc.includes("/reservations/detail?id="), true);

  // Integration into Dashboard & Installments pages
  assert.equal(dashboardSrc.includes("<UpcomingPaymentsTable"), true);
  assert.equal(dashboardSrc.includes('id="upcoming-payments"'), true);
  assert.equal(installmentsSrc.includes("<UpcomingPaymentsTable"), true);
  assert.equal(installmentsSrc.includes("t.upcomingPayments.tabUpcoming"), true);
  assert.equal(installmentsSrc.includes("t.upcomingPayments.tabAllInstallments"), true);
});
