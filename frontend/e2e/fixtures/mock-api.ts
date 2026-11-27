import { Page, Route } from "@playwright/test";
import type { Expense, ExpenseCreatePayload } from "../../src/lib/expenses";
import type { Sale, SaleRequest } from "../../src/lib/sales";

export interface MockApiState {
  sales: Sale[];
  expenses: Expense[];
  customers: Array<{
    id: string;
    colaborador: string;
    numeroContato: string | null;
    cpf: string | null;
    rg: string | null;
    emailGoogleDrive: string | null;
    cep: string | null;
    rua: string | null;
    numeroEndereco: string | null;
    complemento: string | null;
    bairro: string | null;
    cidade: string | null;
    uf: string | null;
    ctf: string | null;
    criatorio: string | null;
    active: boolean;
    createdAt: string;
    updatedAt: string | null;
  }>;
  suppliers: Array<{
    id: string;
    legalName: string;
    tradeName: string | null;
    document: string | null;
    email: string | null;
    phone: string | null;
    paymentMethod: string | null;
    bankName: string | null;
    branchNumber: string | null;
    accountNumber: string | null;
    pixKey: string | null;
    notes: string | null;
    active: boolean;
    createdAt: string;
    updatedAt: string | null;
  }>;
  products: Array<{
    id: string;
    kind: "PRODUCT" | "SERVICE";
    code: string | null;
    description: string;
    unit: string | null;
    quantity: string | null;
    unitPrice: string | null;
    totalPrice: string | null;
    discount: string | null;
    ncm: string | null;
    cstCsosn: string | null;
    cfop: string | null;
    icmsBase: string | null;
    icmsValue: string | null;
    ipiValue: string | null;
    issqnBase: string | null;
    issqnValue: string | null;
    active: boolean;
    createdAt: string;
    updatedAt: string | null;
  }>;
  cashAccounts: Array<{
    id: string;
    name: string;
    channelType: string;
    bankName: string | null;
    branchNumber: string | null;
    accountNumber: string | null;
    pixKey: string | null;
    openingBalance: string;
    active: boolean;
    createdAt: string;
    updatedAt: string | null;
  }>;
  payments: Array<{
    id: string;
    direction: "RECEIPT" | "DISBURSEMENT";
    amount: string;
    paymentDate: string;
    method: string;
    cashAccountId: string | null;
    cashAccountName: string | null;
    reference: string | null;
    refund: boolean;
    reversesPaymentId: string | null;
    status: "POSTED" | "REVERSED";
    idempotencyKey: string | null;
    reversalReason: string | null;
    reversedAt: string | null;
    reversedBy: string | null;
    createdBy: string;
    createdAt: string;
    allocations: Array<{
      id: string;
      receivableId: string | null;
      payableId: string | null;
      amount: string;
      createdAt: string;
    }>;
  }>;
  receivables: Array<{
    id: string;
    saleId: string;
    customerId: string;
    customerName: string;
    customerCpf: string;
    installmentNumber: number;
    installmentCount: number;
    originalAmount: string;
    allocatedAmount: string;
    outstandingAmount: string;
    dueDate: string;
    persistedStatus: string;
    status: string;
    overdue: boolean;
    cancellationReason: string | null;
    cancelledAt: string | null;
    cancelledBy: string | null;
    writeOff: Sale["receivables"][number]["writeOff"];
    paymentHistory: Array<unknown>;
    createdAt: string;
    updatedAt: string | null;
  }>;
  payables: Array<{
    id: string;
    expenseId: string;
    expenseDescription: string;
    categoryId: string;
    categoryName: string;
    supplierId: string;
    supplierName: string;
    installmentNumber: number;
    installmentCount: number;
    originalAmount: string;
    allocatedAmount: string;
    outstandingAmount: string;
    dueDate: string;
    persistedStatus: string;
    status: string;
    overdue: boolean;
    cancellationReason: string | null;
    cancelledAt: string | null;
    cancelledBy: string | null;
    paymentHistory: Array<unknown>;
    createdAt: string;
    updatedAt: string | null;
  }>;
  lastIdempotencyKeys: string[];
  failReconciliationOnce: boolean;
}

export function createInitialMockState(): MockApiState {
  return {
    sales: [],
    expenses: [],
    customers: [
      {
        id: "cust-1",
        colaborador: "Maria Silva",
        numeroContato: "11999990001",
        cpf: "12345678901",
        rg: null,
        emailGoogleDrive: "maria@example.com",
        cep: null,
        rua: null,
        numeroEndereco: null,
        complemento: null,
        bairro: null,
        cidade: "São Paulo",
        uf: "SP",
        ctf: null,
        criatorio: null,
        active: true,
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    suppliers: [
      {
        id: "sup-1",
        legalName: "Fornecedor Alpha Ltda",
        tradeName: "Alpha",
        document: "11222333000181",
        email: "financeiro@alpha.com.br",
        phone: "1133334444",
        paymentMethod: "PIX",
        bankName: "Banco do Brasil",
        branchNumber: "0001",
        accountNumber: "12345-6",
        pixKey: "financeiro@alpha.com.br",
        notes: null,
        active: true,
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    products: [
      {
        id: "prod-1",
        kind: "PRODUCT",
        code: "SKU-001",
        description: "Ração Premium 20kg",
        unit: "UN",
        quantity: "50.0000",
        unitPrice: "120.00",
        totalPrice: "6000.00",
        discount: "0.00",
        ncm: "23099010",
        cstCsosn: "102",
        cfop: "5102",
        icmsBase: null,
        icmsValue: null,
        ipiValue: null,
        issqnBase: null,
        issqnValue: null,
        active: true,
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    cashAccounts: [
      {
        id: "ca-1",
        name: "Conta Corrente Principal",
        channelType: "BANK_ACCOUNT",
        bankName: "Itaú",
        branchNumber: "1234",
        accountNumber: "56789-0",
        pixKey: "caixa@empresa.com.br",
        openingBalance: "1000.00",
        active: true,
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    payments: [
      {
        id: "pmt-1",
        direction: "RECEIPT",
        amount: "850.00",
        paymentDate: "2026-11-15",
        method: "PIX",
        cashAccountId: "ca-1",
        cashAccountName: "Conta Corrente Principal",
        reference: "PIX-2026-001",
        refund: false,
        reversesPaymentId: null,
        status: "POSTED",
        idempotencyKey: "seed-1",
        reversalReason: null,
        reversedAt: null,
        reversedBy: null,
        createdBy: "user-1",
        createdAt: "2026-11-15T12:00:00Z",
        allocations: [],
      },
    ],
    receivables: [
      {
        id: "rec-1",
        saleId: "sale-1",
        customerId: "cust-1",
        customerName: "Maria Silva",
        customerCpf: "12345678901",
        installmentNumber: 1,
        installmentCount: 1,
        originalAmount: "500.00",
        allocatedAmount: "0.00",
        outstandingAmount: "500.00",
        dueDate: "2026-11-10",
        persistedStatus: "OPEN",
        status: "OVERDUE",
        overdue: true,
        cancellationReason: null,
        cancelledAt: null,
        cancelledBy: null,
        writeOff: null,
        paymentHistory: [],
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    payables: [
      {
        id: "pay-1",
        expenseId: "exp-1",
        expenseDescription: "Energia Elétrica",
        categoryId: "cat-1",
        categoryName: "Utilidades",
        supplierId: "sup-1",
        supplierName: "Fornecedor Alpha Ltda",
        installmentNumber: 1,
        installmentCount: 1,
        originalAmount: "300.00",
        allocatedAmount: "0.00",
        outstandingAmount: "300.00",
        dueDate: "2026-11-05",
        persistedStatus: "OPEN",
        status: "OVERDUE",
        overdue: true,
        cancellationReason: null,
        cancelledAt: null,
        cancelledBy: null,
        paymentHistory: [],
        createdAt: "2026-11-01T10:00:00Z",
        updatedAt: null,
      },
    ],
    lastIdempotencyKeys: [],
    failReconciliationOnce: false,
  };
}

function pageOf<T>(content: T[]) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages: Math.max(1, Math.ceil(content.length / 10)),
    first: true,
    last: true,
  };
}

const ADMIN_USER = {
  id: "user-1",
  email: "admin@empresa.com.br",
  fullName: "Admin Financeiro",
  roles: ["ADMINISTRATOR"],
  active: true,
};

export async function installMockApi(page: Page, state: MockApiState = createInitialMockState()) {
  await page.route("**/api/v1/**", async (route: Route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname;
    const method = request.method();

    const json = (body: unknown, status = 200) =>
      route.fulfill({
        status,
        contentType: "application/json",
        body: JSON.stringify(body),
      });

    // Auth endpoints
    if (path === "/api/v1/auth/login" && method === "POST") {
      const payload = request.postDataJSON() as { email?: string; password?: string };
      if (payload.email === "admin@empresa.com.br" && payload.password === "Admin@123") {
        return json({
          accessToken: "mock-jwt-token",
          refreshToken: "mock-refresh-token",
          tokenType: "Bearer",
          expiresIn: 3600,
          user: ADMIN_USER,
        });
      }
      return json({ message: "Credenciais inválidas." }, 401);
    }

    if (path === "/api/v1/auth/me" && method === "GET") {
      return json(ADMIN_USER);
    }

    if (path === "/api/v1/auth/logout" && method === "POST") {
      return route.fulfill({ status: 204 });
    }

    // Finance reconciliation
    if (path === "/api/v1/finance/reconciliation" && method === "GET") {
      if (state.failReconciliationOnce) {
        state.failReconciliationOnce = false;
        return json({ message: "Serviço temporariamente indisponível." }, 503);
      }
      return json({
        reconciledAt: "2026-11-27T12:00:00Z",
        receivablesChecked: state.receivables.length,
        payablesChecked: state.payables.length,
        balanced: true,
        totalReceivableOutstanding: "1500.00",
        totalPayableOutstanding: "700.00",
        discrepancies: [],
      });
    }

    // Cash flow
    if (path === "/api/v1/finance/cash-flow" && method === "GET") {
      const dateFrom = url.searchParams.get("dateFrom");
      const dateTo = url.searchParams.get("dateTo");
      if (!dateFrom && !dateTo) {
        // All-time cash flow: opening 1000 + 2500 = 3500 cash position
        return json({
          accountingBasis: "CASH_BASIS",
          dateField: "paymentDate",
          formulaDescription: "Recebimentos menos pagamentos postados.",
          dateFrom: null,
          dateTo: null,
          totalInflows: "4000.00",
          totalOutflows: "1500.00",
          totalRefunds: "0.00",
          netCashMovement: "2500.00",
          postedTransactionCount: 5,
          byMethod: [],
          byCashAccount: [],
          dailyMovements: [],
        });
      }

      if (dateFrom === "2026-10-01" && dateTo === "2026-10-31") {
        return json({
          accountingBasis: "CASH_BASIS",
          dateField: "paymentDate",
          formulaDescription: "Recebimentos menos pagamentos postados.",
          dateFrom,
          dateTo,
          totalInflows: "2200.00",
          totalOutflows: "900.00",
          totalRefunds: "0.00",
          netCashMovement: "1300.00",
          postedTransactionCount: 3,
          byMethod: [
            {
              method: "PIX",
              inflows: "2200.00",
              outflows: "900.00",
              netCashMovement: "1300.00",
              transactionCount: 3,
            },
          ],
          byCashAccount: [
            {
              cashAccountId: "ca-1",
              cashAccountName: "Conta Corrente Principal",
              inflows: "2200.00",
              outflows: "900.00",
              netCashMovement: "1300.00",
              transactionCount: 3,
            },
          ],
          dailyMovements: [],
        });
      }

      return json({
        accountingBasis: "CASH_BASIS",
        dateField: "paymentDate",
        formulaDescription: "Recebimentos menos pagamentos postados.",
        dateFrom,
        dateTo,
        totalInflows: "1800.00",
        totalOutflows: "600.00",
        totalRefunds: "0.00",
        netCashMovement: "1200.00",
        postedTransactionCount: 2,
        byMethod: [
          {
            method: "PIX",
            inflows: "1800.00",
            outflows: "600.00",
            netCashMovement: "1200.00",
            transactionCount: 2,
          },
        ],
        byCashAccount: [
          {
            cashAccountId: "ca-1",
            cashAccountName: "Conta Corrente Principal",
            inflows: "1800.00",
            outflows: "600.00",
            netCashMovement: "1200.00",
            transactionCount: 2,
          },
        ],
        dailyMovements: [],
      });
    }

    // Cash accounts
    if (path === "/api/v1/finance/cash-accounts" && method === "GET") {
      return json(state.cashAccounts);
    }
    if (path === "/api/v1/finance/cash-accounts" && method === "POST") {
      const payload = request.postDataJSON() as Record<string, string | null>;
      const created = {
        id: `ca-${state.cashAccounts.length + 1}`,
        name: String(payload.name ?? ""),
        channelType: String(payload.channelType ?? "CASH_BOX"),
        bankName: payload.bankName ?? null,
        branchNumber: payload.branchNumber ?? null,
        accountNumber: payload.accountNumber ?? null,
        pixKey: payload.pixKey ?? null,
        openingBalance: String(payload.openingBalance ?? "0.00"),
        active: true,
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.cashAccounts.push(created);
      return json(created, 201);
    }
    if (path.startsWith("/api/v1/finance/cash-accounts/") && method === "DELETE") {
      const id = path.split("/").pop();
      const target = state.cashAccounts.find((a) => a.id === id);
      if (target) target.active = false;
      return route.fulfill({ status: 204 });
    }

    // Payments
    if (path === "/api/v1/finance/payments" && method === "GET") {
      const direction = url.searchParams.get("direction");
      const status = url.searchParams.get("status");
      const filtered = state.payments.filter(
        (p) => (!direction || p.direction === direction) && (!status || p.status === status),
      );
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/finance/payments" && method === "POST") {
      const idem = request.headers()["idempotency-key"];
      if (idem) state.lastIdempotencyKeys.push(idem);
      const payload = request.postDataJSON() as {
        direction: "RECEIPT" | "DISBURSEMENT";
        amount: string;
        paymentDate: string;
        method: string;
        cashAccountId?: string | null;
        reference?: string | null;
      };
      const account = state.cashAccounts.find((a) => a.id === payload.cashAccountId);
      const created = {
        id: `pmt-${state.payments.length + 1}`,
        direction: payload.direction,
        amount: payload.amount,
        paymentDate: payload.paymentDate,
        method: payload.method,
        cashAccountId: payload.cashAccountId ?? null,
        cashAccountName: account?.name ?? null,
        reference: payload.reference ?? null,
        refund: false,
        reversesPaymentId: null,
        status: "POSTED" as const,
        idempotencyKey: idem ?? null,
        reversalReason: null,
        reversedAt: null,
        reversedBy: null,
        createdBy: "user-1",
        createdAt: "2026-11-27T12:00:00Z",
        allocations: [],
      };
      state.payments.unshift(created);
      return json(created, 201);
    }
    if (path.endsWith("/reverse") && path.startsWith("/api/v1/finance/payments/") && method === "POST") {
      const id = path.split("/")[5];
      const payload = request.postDataJSON() as { reason: string };
      const target = state.payments.find((p) => p.id === id);
      if (target) {
        target.status = "REVERSED";
        target.reversalReason = payload.reason;
        target.reversedAt = "2026-11-27T12:05:00Z";
        return json(target);
      }
      return json({ message: "Pagamento não encontrado." }, 404);
    }

    // Customers
    if (path === "/api/v1/customers" && method === "GET") {
      const search = (url.searchParams.get("search") ?? "").toLowerCase();
      const filtered = state.customers.filter((c) =>
        !search || c.colaborador.toLowerCase().includes(search),
      );
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/customers" && method === "POST") {
      const payload = request.postDataJSON() as Record<string, string | null>;
      const created = {
        id: `cust-${state.customers.length + 1}`,
        colaborador: String(payload.colaborador ?? ""),
        numeroContato: payload.numeroContato ?? null,
        cpf: payload.cpf ?? null,
        rg: payload.rg ?? null,
        emailGoogleDrive: payload.emailGoogleDrive ?? null,
        cep: payload.cep ?? null,
        rua: payload.rua ?? null,
        numeroEndereco: payload.numeroEndereco ?? null,
        complemento: payload.complemento ?? null,
        bairro: payload.bairro ?? null,
        cidade: payload.cidade ?? null,
        uf: payload.uf ?? null,
        ctf: payload.ctf ?? null,
        criatorio: payload.criatorio ?? null,
        active: true,
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.customers.unshift(created);
      return json(created, 201);
    }
    if (path.startsWith("/api/v1/customers/") && method === "DELETE") {
      const id = path.split("/").pop();
      const target = state.customers.find((c) => c.id === id);
      if (target) {
        target.active = false;
        return json(target);
      }
      return json({ message: "Cliente não encontrado." }, 404);
    }

    // Suppliers
    if (path === "/api/v1/suppliers" && method === "GET") {
      return json(pageOf(state.suppliers));
    }
    if (path === "/api/v1/suppliers" && method === "POST") {
      const payload = request.postDataJSON() as Record<string, string | null>;
      const created = {
        id: `sup-${state.suppliers.length + 1}`,
        legalName: String(payload.legalName ?? ""),
        tradeName: payload.tradeName ?? null,
        document: payload.document ?? null,
        email: payload.email ?? null,
        phone: payload.phone ?? null,
        paymentMethod: payload.paymentMethod ?? null,
        bankName: payload.bankName ?? null,
        branchNumber: payload.branchNumber ?? null,
        accountNumber: payload.accountNumber ?? null,
        pixKey: payload.pixKey ?? null,
        notes: payload.notes ?? null,
        active: true,
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.suppliers.unshift(created);
      return json(created, 201);
    }
    if (path.startsWith("/api/v1/suppliers/") && method === "DELETE") {
      const id = path.split("/").pop();
      const target = state.suppliers.find((s) => s.id === id);
      if (target) {
        target.active = false;
        return json(target);
      }
      return json({ message: "Fornecedor não encontrado." }, 404);
    }

    // Products
    if (path === "/api/v1/products" && method === "GET") {
      return json(pageOf(state.products));
    }
    if (path === "/api/v1/products" && method === "POST") {
      const payload = request.postDataJSON() as Record<string, string | null>;
      const created = {
        id: `prod-${state.products.length + 1}`,
        kind: (payload.kind as "PRODUCT" | "SERVICE") ?? "PRODUCT",
        code: payload.code ?? null,
        description: String(payload.description ?? ""),
        unit: payload.unit ?? "UN",
        quantity: payload.quantity ?? "1.0000",
        unitPrice: payload.unitPrice ?? "10.00",
        totalPrice: payload.totalPrice ?? "10.00",
        discount: payload.discount ?? "0.00",
        ncm: null,
        cstCsosn: null,
        cfop: null,
        icmsBase: null,
        icmsValue: null,
        ipiValue: null,
        issqnBase: null,
        issqnValue: null,
        active: true,
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.products.unshift(created);
      return json(created, 201);
    }
    if (path.startsWith("/api/v1/products/") && method === "DELETE") {
      const id = path.split("/").pop();
      const target = state.products.find((p) => p.id === id);
      if (target) {
        target.active = false;
        return json(target);
      }
      return json({ message: "Produto não encontrado." }, 404);
    }

    // Sales
    if (path === "/api/v1/sales" && method === "GET") {
      const search = (url.searchParams.get("search") ?? "").toLowerCase();
      const status = url.searchParams.get("status");
      const filtered = state.sales.filter(
        (sale) =>
          (!search ||
            sale.customerName.toLowerCase().includes(search) ||
            (sale.notes ?? "").toLowerCase().includes(search)) &&
          (!status || sale.status === status),
      );
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/sales" && method === "POST") {
      const payload = request.postDataJSON() as SaleRequest;
      const customer = state.customers.find((item) => item.id === payload.customerId);
      if (!customer) return json({ message: "Cliente não encontrado." }, 404);
      const saleId = `sale-${state.sales.length + 1}`;
      const saleDate = payload.saleDate ?? "2026-11-27";
      const items = payload.items.map((item, index) => {
        const product = state.products.find((candidate) => candidate.id === item.productId);
        const quantity = Number(item.quantity);
        const unitPrice = Number(item.unitPrice ?? product?.unitPrice ?? 0);
        const discount = Number(item.discount ?? 0);
        const grossAmount = quantity * unitPrice;
        return {
          id: `${saleId}-item-${index + 1}`,
          productId: item.productId,
          kind: product?.kind ?? "PRODUCT",
          code: product?.code ?? null,
          description: product?.description ?? "Produto",
          unit: product?.unit ?? "UN",
          quantity: item.quantity,
          unitPrice: unitPrice.toFixed(2),
          grossAmount: grossAmount.toFixed(2),
          discount: discount.toFixed(2),
          netAmount: (grossAmount - discount).toFixed(2),
          createdAt: "2026-11-27T12:00:00Z",
        } satisfies Sale["items"][number];
      });
      const subtotal = items.reduce((sum, item) => sum + Number(item.grossAmount), 0);
      const itemDiscount = items.reduce((sum, item) => sum + Number(item.discount), 0);
      const saleDiscount = Number(payload.saleDiscount ?? 0);
      const additionalCharges = Number(payload.additionalCharges ?? 0);
      const total = subtotal - itemDiscount - saleDiscount + additionalCharges;
      const installmentCount = payload.installmentCount ?? 1;
      const amountPerInstallment = total / installmentCount;
      const schedule = Array.from({ length: installmentCount }, (_, index) => ({
        id: `${saleId}-schedule-${index + 1}`,
        installmentNumber: index + 1,
        installmentCount,
        dueDate: payload.firstDueDate ?? saleDate,
        amount: amountPerInstallment.toFixed(2),
      })) satisfies Sale["installmentSchedule"];
      const receivables =
        payload.confirmImmediately === false
          ? []
          : schedule.map((installment): Sale["receivables"][number] => ({
              id: `${saleId}-rec-${installment.installmentNumber}`,
              saleId,
              customerId: customer.id,
              customerName: customer.colaborador,
              customerCpf: customer.cpf ?? "",
              installmentNumber: installment.installmentNumber,
              installmentCount,
              originalAmount: installment.amount,
              allocatedAmount: "0.00",
              outstandingAmount: installment.amount,
              dueDate: installment.dueDate,
              persistedStatus: "OPEN" as const,
              status: "OPEN" as const,
              overdue: false,
              cancellationReason: null,
              cancelledAt: null,
              cancelledBy: null,
              writeOff: null,
              paymentHistory: [],
              createdAt: "2026-11-27T12:00:00Z",
              updatedAt: null,
            }));
      const sale: Sale = {
        id: saleId,
        customerId: customer.id,
        customerName: customer.colaborador,
        customerCpf: customer.cpf ?? "",
        saleDate,
        persistedStatus: payload.confirmImmediately === false ? "DRAFT" : "PENDING",
        status: payload.confirmImmediately === false ? "DRAFT" : "PENDING",
        subtotalAmount: subtotal.toFixed(2),
        itemDiscountTotal: itemDiscount.toFixed(2),
        saleDiscount: saleDiscount.toFixed(2),
        additionalCharges: additionalCharges.toFixed(2),
        totalAmount: total.toFixed(2),
        allocatedAmount: "0.00",
        outstandingAmount: total.toFixed(2),
        notes: payload.notes ?? null,
        cancellationReason: null,
        cancelledAt: null,
        cancelledBy: null,
        items,
        installmentSchedule: schedule,
        receivables,
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.sales.unshift(sale);
      state.receivables.unshift(...receivables);
      return json(sale, 201);
    }

    // Receivables & Payables & Expenses
    if (path === "/api/v1/finance/receivables" && method === "GET") {
      const status = url.searchParams.get("status");
      const filtered = state.receivables.filter((r) => !status || r.status === status);
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/finance/payables" && method === "GET") {
      const status = url.searchParams.get("status");
      const filtered = state.payables.filter((p) => !status || p.status === status);
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/finance/expenses" && method === "GET") {
      const search = (url.searchParams.get("search") ?? "").toLowerCase();
      const filtered = state.expenses.filter(
        (expense) =>
          !search ||
          expense.description.toLowerCase().includes(search) ||
          expense.categoryName.toLowerCase().includes(search) ||
          expense.supplierName.toLowerCase().includes(search),
      );
      return json(pageOf(filtered));
    }
    if (path === "/api/v1/finance/expenses" && method === "POST") {
      const payload = request.postDataJSON() as ExpenseCreatePayload;
      const category = { id: payload.categoryId, name: "Utilidades" };
      const supplier = state.suppliers.find((item) => item.id === payload.supplierId);
      if (!supplier) return json({ message: "Fornecedor não encontrado." }, 404);
      const expenseId = `exp-${state.expenses.length + 1}`;
      const payable = {
        id: `pay-${state.payables.length + 1}`,
        expenseId,
        expenseDescription: payload.description,
        categoryId: category.id,
        categoryName: category.name,
        supplierId: supplier.id,
        supplierName: supplier.legalName,
        installmentNumber: 1,
        installmentCount: 1,
        originalAmount: payload.amount,
        allocatedAmount: "0.00",
        outstandingAmount: payload.amount,
        dueDate: payload.dueDate,
        persistedStatus: "OPEN",
        status: "OPEN",
        overdue: false,
        cancellationReason: null,
        cancelledAt: null,
        cancelledBy: null,
        paymentHistory: [],
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      } satisfies Expense["payables"][number];
      state.payables.unshift(payable);
      const expense: Expense = {
        id: expenseId,
        categoryId: category.id,
        categoryName: category.name,
        supplierId: supplier.id,
        supplierName: supplier.legalName,
        description: payload.description,
        amount: payload.amount,
        totalAmount: payload.amount,
        allocatedAmount: "0.00",
        outstandingAmount: payload.amount,
        issueDate: payload.issueDate,
        dueDate: payload.dueDate,
        recurring: payload.recurring,
        recurrenceInterval: payload.recurrenceInterval ?? null,
        recurrenceOccurrences: payload.recurrenceOccurrences ?? null,
        status: "POSTED",
        notes: payload.notes ?? null,
        cancellationReason: null,
        cancelledAt: null,
        cancelledBy: null,
        payables: [payable],
        attachments: [],
        createdAt: "2026-11-27T12:00:00Z",
        updatedAt: null,
      };
      state.expenses.unshift(expense);
      return json(expense, 201);
    }
    if (path === "/api/v1/finance/expense-categories" && method === "GET") {
      return json([{ id: "cat-1", name: "Utilidades", description: null, active: true, createdAt: "2026-11-01T10:00:00Z", updatedAt: null }]);
    }

    return json({ message: `Rota não mockada: ${method} ${path}` }, 404);
  });

  return state;
}

export async function loginAsAdmin(page: Page) {
  await page.goto("/login");
  await page.getByLabel(/e-mail/i).fill("admin@empresa.com.br");
  await page.getByLabel(/senha/i).fill("Admin@123");
  await page.getByRole("button", { name: /entrar/i }).click();
  await page.waitForURL("**/");
}
