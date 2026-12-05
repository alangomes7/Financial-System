import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse, ProductKind } from "./products";

export type SaleStatus =
  | "DRAFT"
  | "PENDING"
  | "PARTIALLY_PAID"
  | "PAID"
  | "OVERDUE"
  | "CANCELLED"
  | "REFUNDED";

export type ReceivableStatus =
  | "OPEN"
  | "PARTIALLY_PAID"
  | "PAID"
  | "OVERDUE"
  | "CANCELLED"
  | "WRITTEN_OFF";

export type PaymentMethod =
  | "CASH"
  | "PIX"
  | "BANK_TRANSFER"
  | "CREDIT_CARD"
  | "DEBIT_CARD"
  | "BOLETO"
  | "OTHER";

export type PaymentStatus = "POSTED" | "REVERSED";

export interface SaleItem {
  id: string;
  productId: string;
  kind: ProductKind;
  code: string | null;
  description: string;
  unit: string | null;
  quantity: string;
  unitPrice: string;
  grossAmount: string;
  discount: string;
  netAmount: string;
  createdAt: string;
}

export interface InstallmentSchedule {
  id: string;
  installmentNumber: number;
  installmentCount: number;
  dueDate: string;
  amount: string;
}

export interface PaymentAllocation {
  id: string;
  paymentId: string;
  receivableId: string;
  amount: string;
  paymentDate: string;
  method: PaymentMethod;
  reference: string | null;
  status: PaymentStatus;
  createdAt: string;
}

export interface WriteOff {
  id: string;
  receivableId: string;
  amount: string;
  isWriteOff: boolean;
  writtenOffAt: string;
  reason: string;
  actorId: string;
  createdAt: string;
}

export interface AccountReceivable {
  id: string;
  saleId: string;
  customerId: string;
  customerName: string;
  customerCpf: string;
  customerPhone: string | null;
  installmentNumber: number;
  installmentCount: number;
  originalAmount: string;
  allocatedAmount: string;
  outstandingAmount: string;
  dueDate: string;
  persistedStatus: ReceivableStatus;
  status: ReceivableStatus;
  overdue: boolean;
  cancellationReason: string | null;
  cancelledAt: string | null;
  cancelledBy: string | null;
  writeOff: WriteOff | null;
  paymentHistory: PaymentAllocation[];
  createdAt: string;
  updatedAt: string | null;
}

export interface Sale {
  id: string;
  customerId: string;
  customerName: string;
  customerCpf: string;
  customerPhone: string | null;
  saleDate: string;
  persistedStatus: SaleStatus;
  status: SaleStatus;
  subtotalAmount: string;
  itemDiscountTotal: string;
  saleDiscount: string;
  additionalCharges: string;
  totalAmount: string;
  allocatedAmount: string;
  outstandingAmount: string;
  notes: string | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  cancelledBy: string | null;
  items: SaleItem[];
  installmentSchedule: InstallmentSchedule[];
  receivables: AccountReceivable[];
  createdAt: string;
  updatedAt: string | null;
}

export interface SaleItemRequest {
  productId: string;
  quantity: string;
  unitPrice?: string | null;
  discount?: string | null;
}

export interface InstallmentRequest {
  dueDate: string;
  amount?: string | null;
}

export interface InstallmentBalanceAdjustment {
  installmentNumber: number;
  outstandingAmount: string;
}

export interface SaleRequest {
  customerId: string;
  saleDate?: string | null;
  confirmImmediately?: boolean;
  items: SaleItemRequest[];
  saleDiscount?: string | null;
  additionalCharges?: string | null;
  notes?: string | null;
  installmentCount?: number | null;
  firstDueDate?: string | null;
  installmentIntervalDays?: number | null;
  installments?: InstallmentRequest[] | null;
}

export interface SalePaymentRequest {
  receivableId?: string | null;
  amount: string;
  paymentDate?: string | null;
  method: PaymentMethod;
  reference?: string | null;
}

export async function adjustSaleInstallments(
  token: string,
  saleId: string,
  installments: InstallmentBalanceAdjustment[],
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${saleId}/installments`,
    {
      method: "PUT",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ installments }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao ajustar parcelas da venda");
}

export interface FetchSalesParams {
  search?: string;
  customerId?: string;
  status?: SaleStatus;
  page?: number;
  size?: number;
  sort?: string;
}

export interface FetchReceivablesParams {
  search?: string;
  customerId?: string;
  saleId?: string;
  status?: ReceivableStatus;
  dueFrom?: string;
  dueTo?: string;
  page?: number;
  size?: number;
  sort?: string;
}

async function handleResponse<T>(response: Response, fallbackMessage: string): Promise<T> {
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = await response.json();
    } catch {
      // Non-JSON errors use the status-based message below.
    }
    const message = payload?.message || `${fallbackMessage} (HTTP ${response.status})`;
    throw new AuthError(message, response.status, payload);
  }
  return (await response.json()) as T;
}

function authHeaders(token: string): HeadersInit {
  return { Authorization: `Bearer ${token}`, Accept: "application/json" };
}

export async function fetchSales(
  token: string,
  params: FetchSalesParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<Sale>> {
  const query = new URLSearchParams();
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.customerId) query.set("customerId", params.customerId);
  if (params.status) query.set("status", params.status);
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const queryString = query.toString();
  const url = `${baseUrl}/sales${queryString ? `?${queryString}` : ""}`;
  const response = await authorizedFetch(
    url,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<Sale>>(response, "Falha ao listar vendas");
}

export async function fetchSaleById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${id}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao carregar venda");
}

export async function createSale(
  token: string,
  data: SaleRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao registrar venda");
}

export async function confirmSale(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${id}/confirm`,
    {
      method: "POST",
      headers: authHeaders(token),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao confirmar venda");
}

export async function cancelSale(
  token: string,
  id: string,
  reason: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${id}/cancel`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao cancelar venda");
}

export async function recordSalePayment(
  token: string,
  saleId: string,
  data: SalePaymentRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Sale> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${saleId}/payments`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Sale>(response, "Falha ao registrar recebimento na venda");
}

export async function fetchSaleReceivables(
  token: string,
  saleId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AccountReceivable[]> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${saleId}/receivables`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AccountReceivable[]>(response, "Falha ao carregar contas a receber da venda");
}

export async function fetchReceivables(
  token: string,
  params: FetchReceivablesParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<AccountReceivable>> {
  const query = new URLSearchParams();
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.customerId) query.set("customerId", params.customerId);
  if (params.saleId) query.set("saleId", params.saleId);
  if (params.status) query.set("status", params.status);
  if (params.dueFrom) query.set("dueFrom", params.dueFrom);
  if (params.dueTo) query.set("dueTo", params.dueTo);
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const queryString = query.toString();
  const url = `${baseUrl}/finance/receivables${queryString ? `?${queryString}` : ""}`;
  const response = await authorizedFetch(
    url,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<AccountReceivable>>(
    response,
    "Falha ao listar contas a receber",
  );
}

export async function fetchReceivableById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AccountReceivable> {
  const response = await authorizedFetch(
    `${baseUrl}/finance/receivables/${id}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AccountReceivable>(response, "Falha ao carregar conta a receber");
}

export async function recordReceivablePayment(
  token: string,
  receivableId: string,
  data: Omit<SalePaymentRequest, "receivableId">,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AccountReceivable> {
  const response = await authorizedFetch(
    `${baseUrl}/finance/receivables/${receivableId}/payments`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AccountReceivable>(response, "Falha ao registrar recebimento");
}

export async function cancelReceivable(
  token: string,
  receivableId: string,
  reason: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AccountReceivable> {
  const response = await authorizedFetch(
    `${baseUrl}/finance/receivables/${receivableId}/cancel`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AccountReceivable>(response, "Falha ao cancelar título a receber");
}

export async function writeOffReceivable(
  token: string,
  receivableId: string,
  reason: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AccountReceivable> {
  const response = await authorizedFetch(
    `${baseUrl}/finance/receivables/${receivableId}/write-off`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AccountReceivable>(response, "Falha ao baixar título como incobrável");
}

export async function downloadSalePdf(
  token: string,
  saleId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Blob> {
  const response = await authorizedFetch(
    `${baseUrl}/sales/${saleId}/pdf`,
    {
      method: "GET",
      headers: { Authorization: `Bearer ${token}` },
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = await response.json();
    } catch {
      // ignore non-JSON errors
    }
    throw new AuthError(
      payload?.message || `Falha ao baixar PDF da venda (HTTP ${response.status})`,
      response.status,
      payload,
    );
  }
  return await response.blob();
}
