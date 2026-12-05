import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./products";
import { PaymentMethod, PaymentStatus } from "./sales";

export type ExpenseStatus = "POSTED" | "CANCELLED";

export type RecurrenceInterval =
  | "WEEKLY"
  | "BIWEEKLY"
  | "MONTHLY"
  | "QUARTERLY"
  | "YEARLY";

export type PayableStatus =
  | "OPEN"
  | "PARTIALLY_PAID"
  | "PAID"
  | "OVERDUE"
  | "CANCELLED"
  | "WRITTEN_OFF";

export interface ExpenseCategory {
  id: string;
  name: string;
  description: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string | null;
}

export interface ExpenseCategoryPayload {
  name: string;
  description?: string | null;
}

export interface PayablePaymentAllocation {
  id: string;
  paymentId: string;
  payableId: string;
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  reference: string | null;
  status: PaymentStatus;
  createdAt: string;
}

export interface ExpenseAttachment {
  id: string;
  expenseId: string;
  originalFilename: string;
  contentType: string;
  fileSize: number;
  uploadedBy: string;
  createdAt: string;
}

export interface AccountPayable {
  id: string;
  expenseId: string;
  expenseDescription: string;
  categoryId: string;
  categoryName: string;
  supplierId: string | null;
  supplierName: string | null;
  installmentNumber: number;
  installmentCount: number;
  originalAmount: string;
  allocatedAmount: string;
  outstandingAmount: string;
  dueDate: string;
  persistedStatus: PayableStatus;
  status: PayableStatus;
  overdue: boolean;
  cancellationReason: string | null;
  cancelledAt: string | null;
  cancelledBy: string | null;
  paymentHistory: PayablePaymentAllocation[];
  createdAt: string;
  updatedAt: string | null;
}

export interface Expense {
  id: string;
  categoryId: string;
  categoryName: string;
  supplierId: string | null;
  supplierName: string | null;
  description: string;
  amount: string;
  totalAmount: string;
  allocatedAmount: string;
  outstandingAmount: string;
  issueDate: string;
  dueDate: string;
  recurring: boolean;
  recurrenceInterval: RecurrenceInterval | null;
  recurrenceOccurrences: number | null;
  status: ExpenseStatus;
  notes: string | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  cancelledBy: string | null;
  payables: AccountPayable[];
  attachments: ExpenseAttachment[];
  createdAt: string;
  updatedAt: string | null;
}

export interface ExpenseCreatePayload {
  categoryId: string;
  supplierId?: string | null;
  supplierName?: string | null;
  description: string;
  amount: string;
  issueDate: string;
  dueDate: string;
  recurring: boolean;
  recurrenceInterval?: RecurrenceInterval | null;
  recurrenceOccurrences?: number | null;
  notes?: string | null;
}

export interface PayablePaymentPayload {
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  reference?: string | null;
}

export interface ExpenseListParams {
  search?: string;
  categoryId?: string;
  supplierId?: string;
  status?: ExpenseStatus;
  recurring?: boolean;
  issueFrom?: string;
  issueTo?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface PayableListParams {
  search?: string;
  supplierId?: string;
  expenseId?: string;
  categoryId?: string;
  status?: PayableStatus;
  dueFrom?: string;
  dueTo?: string;
  page?: number;
  size?: number;
  sort?: string;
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
      ? "Você não tem permissão para acessar despesas e contas a pagar."
      : response.status === 401
        ? "Sua sessão expirou. Faça login novamente."
        : `Falha na operação (HTTP ${response.status}).`);
  return new AuthError(message, response.status, payload);
}

function authHeaders(token: string, includeJson = true): HeadersInit {
  const headers: Record<string, string> = {
    Authorization: `Bearer ${token}`,
  };
  if (includeJson) {
    headers["Content-Type"] = "application/json";
  }
  return headers;
}

// ---------------------------------------------------------------------------
// Expense Categories
// ---------------------------------------------------------------------------

export async function fetchExpenseCategories(
  token: string,
  active?: boolean,
): Promise<ExpenseCategory[]> {
  const query = new URLSearchParams();
  if (active !== undefined) {
    query.set("active", String(active));
  }
  const suffix = query.toString() ? `?${query.toString()}` : "";
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/expense-categories${suffix}`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as ExpenseCategory[];
}

export async function createExpenseCategory(
  token: string,
  payload: ExpenseCategoryPayload,
): Promise<ExpenseCategory> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/expense-categories`, {
    method: "POST",
    headers: authHeaders(token),
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as ExpenseCategory;
}

// ---------------------------------------------------------------------------
// Expenses
// ---------------------------------------------------------------------------

export async function fetchExpenses(
  token: string,
  params: ExpenseListParams = {},
): Promise<PageResponse<Expense>> {
  const query = new URLSearchParams();
  if (params.search && params.search.trim().length > 0) {
    query.set("search", params.search.trim());
  }
  if (params.categoryId) {
    query.set("categoryId", params.categoryId);
  }
  if (params.supplierId) {
    query.set("supplierId", params.supplierId);
  }
  if (params.status) {
    query.set("status", params.status);
  }
  if (params.recurring !== undefined) {
    query.set("recurring", String(params.recurring));
  }
  if (params.issueFrom) {
    query.set("issueFrom", params.issueFrom);
  }
  if (params.issueTo) {
    query.set("issueTo", params.issueTo);
  }
  query.set("page", String(params.page ?? 0));
  query.set("size", String(params.size ?? 20));
  query.set("sort", params.sort ?? "issueDate,desc");

  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/expenses?${query.toString()}`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as PageResponse<Expense>;
}

export async function fetchExpenseById(token: string, id: string): Promise<Expense> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/expenses/${id}`, {
    method: "GET",
    headers: authHeaders(token, false),
    cache: "no-store",
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as Expense;
}

export async function createExpense(
  token: string,
  payload: ExpenseCreatePayload,
): Promise<Expense> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/expenses`, {
    method: "POST",
    headers: authHeaders(token),
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as Expense;
}

export async function cancelExpense(
  token: string,
  id: string,
  reason: string,
): Promise<Expense> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/expenses/${id}/cancel`, {
    method: "POST",
    headers: authHeaders(token),
    body: JSON.stringify({ reason }),
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as Expense;
}

// ---------------------------------------------------------------------------
// Attachments
// ---------------------------------------------------------------------------

export async function uploadExpenseAttachment(
  token: string,
  expenseId: string,
  file: File,
): Promise<ExpenseAttachment> {
  const formData = new FormData();
  formData.append("file", file);

  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/expenses/${expenseId}/attachments`,
    {
      method: "POST",
      headers: authHeaders(token, false),
      body: formData,
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as ExpenseAttachment;
}

export async function downloadExpenseAttachment(
  token: string,
  expenseId: string,
  attachmentId: string,
): Promise<Blob> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/expenses/${expenseId}/attachments/${attachmentId}/download`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return await response.blob();
}

export async function deleteExpenseAttachment(
  token: string,
  expenseId: string,
  attachmentId: string,
): Promise<void> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/expenses/${expenseId}/attachments/${attachmentId}`,
    {
      method: "DELETE",
      headers: authHeaders(token, false),
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
}

// ---------------------------------------------------------------------------
// Accounts Payable
// ---------------------------------------------------------------------------

export async function fetchPayables(
  token: string,
  params: PayableListParams = {},
): Promise<PageResponse<AccountPayable>> {
  const query = new URLSearchParams();
  if (params.search && params.search.trim().length > 0) {
    query.set("search", params.search.trim());
  }
  if (params.supplierId) {
    query.set("supplierId", params.supplierId);
  }
  if (params.expenseId) {
    query.set("expenseId", params.expenseId);
  }
  if (params.categoryId) {
    query.set("categoryId", params.categoryId);
  }
  if (params.status) {
    query.set("status", params.status);
  }
  if (params.dueFrom) {
    query.set("dueFrom", params.dueFrom);
  }
  if (params.dueTo) {
    query.set("dueTo", params.dueTo);
  }
  query.set("page", String(params.page ?? 0));
  query.set("size", String(params.size ?? 20));
  query.set("sort", params.sort ?? "dueDate,asc");

  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payables?${query.toString()}`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as PageResponse<AccountPayable>;
}

export async function fetchPayableById(
  token: string,
  id: string,
): Promise<AccountPayable> {
  const response = await authorizedFetch(`${getApiBaseUrl()}/finance/payables/${id}`, {
    method: "GET",
    headers: authHeaders(token, false),
    cache: "no-store",
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as AccountPayable;
}

export async function recordPayablePayment(
  token: string,
  payableId: string,
  payload: PayablePaymentPayload,
): Promise<AccountPayable> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payables/${payableId}/payments`,
    {
      method: "POST",
      headers: authHeaders(token),
      body: JSON.stringify(payload),
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as AccountPayable;
}

export async function cancelPayable(
  token: string,
  payableId: string,
  reason: string,
): Promise<AccountPayable> {
  const response = await authorizedFetch(
    `${getApiBaseUrl()}/finance/payables/${payableId}/cancel`,
    {
      method: "POST",
      headers: authHeaders(token),
      body: JSON.stringify({ reason }),
    },
  );
  if (!response.ok) {
    throw await parseError(response);
  }
  return (await response.json()) as AccountPayable;
}
