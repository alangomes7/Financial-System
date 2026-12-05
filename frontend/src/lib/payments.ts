import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./products";
import { PaymentMethod, PaymentStatus } from "./sales";

export type PaymentDirection = "RECEIPT" | "DISBURSEMENT";

export type CashAccountType =
  | "CASH_BOX"
  | "BANK_ACCOUNT"
  | "PIX_ACCOUNT"
  | "CARD_CLEARING"
  | "OTHER";

export interface CashAccount {
  id: string;
  name: string;
  channelType: CashAccountType;
  bankName: string | null;
  branchNumber: string | null;
  accountNumber: string | null;
  pixKey: string | null;
  openingBalance: string;
  active: boolean;
  createdAt: string;
  updatedAt: string | null;
}

export interface CashAccountPayload {
  name: string;
  channelType: CashAccountType;
  bankName?: string | null;
  branchNumber?: string | null;
  accountNumber?: string | null;
  pixKey?: string | null;
  openingBalance?: string | null;
}

export interface PaymentRefundPayload {
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  cashAccountId?: string | null;
  reason: string;
  reference?: string | null;
}

export interface PaymentAllocationDetail {
  id: string;
  receivableId: string | null;
  payableId: string | null;
  amount: string;
  createdAt: string;
}

export interface PaymentRecord {
  id: string;
  direction: PaymentDirection;
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  cashAccountId: string | null;
  cashAccountName: string | null;
  reference: string | null;
  refund: boolean;
  reversesPaymentId: string | null;
  status: PaymentStatus;
  idempotencyKey: string | null;
  reversalReason: string | null;
  reversedAt: string | null;
  reversedBy: string | null;
  createdBy: string;
  createdAt: string;
  allocations: PaymentAllocationDetail[];
}

export interface PaymentPostPayload {
  direction: PaymentDirection;
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  cashAccountId?: string | null;
  reference?: string | null;
  idempotencyKey?: string | null;
  allocations: Array<{
    receivableId?: string | null;
    payableId?: string | null;
    amount: string;
  }>;
}

export interface CashFlowSummary {
  accountingBasis: string;
  dateField: string;
  formulaDescription: string;
  dateFrom: string | null;
  dateTo: string | null;
  totalInflows: string;
  totalOutflows: string;
  totalRefunds: string;
  netCashMovement: string;
  postedTransactionCount: number;
  byMethod: Array<{
    method: PaymentMethod;
    inflows: string;
    outflows: string;
    netCashMovement: string;
    transactionCount: number;
  }>;
  byCashAccount: Array<{
    cashAccountId: string | null;
    cashAccountName: string;
    inflows: string;
    outflows: string;
    netCashMovement: string;
    transactionCount: number;
  }>;
  dailyMovements: Array<{
    date: string;
    inflows: string;
    outflows: string;
    netCashMovement: string;
  }>;
}

export interface BalanceReconciliation {
  reconciledAt: string;
  receivablesChecked: number;
  payablesChecked: number;
  balanced: boolean;
  totalReceivableOutstanding: string;
  totalPayableOutstanding: string;
  discrepancies: Array<{
    obligationType: string;
    obligationId: string;
    originalAmount: string;
    storedAllocatedAmount: string;
    computedAllocatedAmount: string;
    storedOutstandingAmount: string;
    computedOutstandingAmount: string;
  }>;
}

async function parseError(response: Response): Promise<AuthError> {
  let payload: ApiErrorPayload | undefined;
  try {
    payload = (await response.json()) as ApiErrorPayload;
  } catch {
    payload = undefined;
  }
  const message =
    payload?.message ||
    (response.status === 403
      ? "Você não tem permissão para acessar pagamentos e fluxo de caixa."
      : response.status === 401
        ? "Sua sessão expirou. Faça login novamente."
        : `Falha na operação (HTTP ${response.status}).`);
  return new AuthError(message, response.status, payload);
}

function authHeaders(
  token: string,
  includeJson = true,
  idempotencyKey?: string,
): HeadersInit {
  const headers: Record<string, string> = {
    Authorization: `Bearer ${token}`,
  };
  if (includeJson) {
    headers["Content-Type"] = "application/json";
  }
  if (idempotencyKey) {
    headers["Idempotency-Key"] = idempotencyKey;
  }
  return headers;
}

export async function fetchCashAccounts(
  token: string,
  active?: boolean,
): Promise<CashAccount[]> {
  const suffix = active !== undefined ? `?active=${String(active)}` : "";
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/cash-accounts${suffix}`, {
    method: "GET",
    headers: authHeaders(token, false),
    cache: "no-store",
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as CashAccount[];
}

export async function createCashAccount(
  token: string,
  payload: CashAccountPayload,
): Promise<CashAccount> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/cash-accounts`, {
    method: "POST",
    headers: authHeaders(token, true),
    body: JSON.stringify(payload),
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as CashAccount;
}

export async function updateCashAccount(
  token: string,
  id: string,
  payload: CashAccountPayload,
): Promise<CashAccount> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/cash-accounts/${id}`, {
    method: "PUT",
    headers: authHeaders(token, true),
    body: JSON.stringify(payload),
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as CashAccount;
}

export async function deactivateCashAccount(
  token: string,
  id: string,
): Promise<void> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/cash-accounts/${id}`, {
    method: "DELETE",
    headers: authHeaders(token, false),
  });
  if (!response.ok) throw await parseError(response);
}

export async function fetchPayments(
  token: string,
  params: {
    direction?: PaymentDirection;
    status?: PaymentStatus;
    method?: PaymentMethod;
    cashAccountId?: string;
    dateFrom?: string;
    dateTo?: string;
    page?: number;
    size?: number;
    sort?: string;
  } = {},
): Promise<PageResponse<PaymentRecord>> {
  const query = new URLSearchParams();
  if (params.direction) query.set("direction", params.direction);
  if (params.status) query.set("status", params.status);
  if (params.method) query.set("method", params.method);
  if (params.cashAccountId) query.set("cashAccountId", params.cashAccountId);
  if (params.dateFrom) query.set("dateFrom", params.dateFrom);
  if (params.dateTo) query.set("dateTo", params.dateTo);
  query.set("page", String(params.page ?? 0));
  query.set("size", String(params.size ?? 20));
  if (params.sort) query.set("sort", params.sort);

  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payments?${query.toString()}`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
  );
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as PageResponse<PaymentRecord>;
}

export async function postPayment(
  token: string,
  payload: PaymentPostPayload,
  idempotencyKey?: string,
): Promise<PaymentRecord> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/payments`, {
    method: "POST",
    headers: authHeaders(token, true, idempotencyKey),
    body: JSON.stringify(payload),
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as PaymentRecord;
}

export async function reversePayment(
  token: string,
  paymentId: string,
  reason: string,
  reversalDate?: string,
  idempotencyKey?: string,
): Promise<PaymentRecord> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payments/${paymentId}/reverse`,
    {
      method: "POST",
      headers: authHeaders(token, true, idempotencyKey),
      body: JSON.stringify({ reason, reversalDate: reversalDate || null }),
    },
  );
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as PaymentRecord;
}

export async function refundPayment(
  token: string,
  paymentId: string,
  payload: PaymentRefundPayload,
  idempotencyKey?: string,
): Promise<PaymentRecord> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payments/${paymentId}/refund`,
    {
      method: "POST",
      headers: authHeaders(token, true, idempotencyKey),
      body: JSON.stringify(payload),
    },
  );
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as PaymentRecord;
}

export async function fetchCashFlowSummary(
  token: string,
  params: {
    dateFrom?: string;
    dateTo?: string;
    cashAccountId?: string;
    method?: PaymentMethod;
  } = {},
): Promise<CashFlowSummary> {
  const query = new URLSearchParams();
  if (params.dateFrom) query.set("dateFrom", params.dateFrom);
  if (params.dateTo) query.set("dateTo", params.dateTo);
  if (params.cashAccountId) query.set("cashAccountId", params.cashAccountId);
  if (params.method) query.set("method", params.method);
  const suffix = query.toString() ? `?${query.toString()}` : "";

  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/cash-flow${suffix}`, {
    method: "GET",
    headers: authHeaders(token, false),
    cache: "no-store",
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as CashFlowSummary;
}

export async function fetchBalanceReconciliation(
  token: string,
): Promise<BalanceReconciliation> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/reconciliation`, {
    method: "GET",
    headers: authHeaders(token, false),
    cache: "no-store",
  });
  if (!response.ok) throw await parseError(response);
  return (await response.json()) as BalanceReconciliation;
}
