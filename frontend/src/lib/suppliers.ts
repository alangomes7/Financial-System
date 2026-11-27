import { getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";

export interface Supplier {
  id: string;
  legalName: string;
  tradeName: string | null;
  taxDocument: string | null;
  contactName: string | null;
  email: string | null;
  phone: string | null;
  cep: string | null;
  street: string | null;
  addressNumber: string | null;
  complement: string | null;
  neighborhood: string | null;
  city: string | null;
  state: string | null;
  bankName: string | null;
  bankBranch: string | null;
  bankAccount: string | null;
  pixKey: string | null;
  preferredPaymentMethod: SupplierPaymentMethod | null;
  defaultPaymentTermDays: number | null;
  notes: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string | null;
}

export type SupplierPaymentMethod = "PIX" | "BANK_TRANSFER" | "BOLETO" | "CASH" | "OTHER";

export interface SupplierRequest {
  legalName: string;
  tradeName?: string | null;
  taxDocument?: string | null;
  contactName?: string | null;
  email?: string | null;
  phone?: string | null;
  cep?: string | null;
  street?: string | null;
  addressNumber?: string | null;
  complement?: string | null;
  neighborhood?: string | null;
  city?: string | null;
  state?: string | null;
  bankName?: string | null;
  bankBranch?: string | null;
  bankAccount?: string | null;
  pixKey?: string | null;
  preferredPaymentMethod?: SupplierPaymentMethod | null;
  defaultPaymentTermDays?: number | null;
  notes?: string | null;
}

export interface SupplierPageResponse {
  content: Supplier[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface FetchSuppliersParams {
  search?: string;
  active?: boolean;
  page?: number;
  size?: number;
  sort?: string;
}

async function handleSupplierResponse<T>(
  response: Response,
  fallbackMessage: string,
): Promise<T> {
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = await response.json();
    } catch {
      // ignore non-json error response
    }
    const message = payload?.message || `${fallbackMessage} (HTTP ${response.status})`;
    throw new AuthError(message, response.status, payload);
  }
  return (await response.json()) as T;
}

export async function fetchSuppliers(
  token: string,
  params: FetchSuppliersParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<SupplierPageResponse> {
  const query = new URLSearchParams();
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.active !== undefined) query.set("active", String(params.active));
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const queryString = query.toString();
  const url = `${baseUrl}/suppliers${queryString ? `?${queryString}` : ""}`;
  const response = await fetchFn(url, {
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: "application/json",
    },
    cache: "no-store",
  });
  return handleSupplierResponse<SupplierPageResponse>(response, "Falha ao listar fornecedores");
}

export async function fetchSupplierById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Supplier> {
  const response = await fetchFn(`${baseUrl}/suppliers/${id}`, {
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: "application/json",
    },
    cache: "no-store",
  });
  return handleSupplierResponse<Supplier>(response, "Falha ao carregar fornecedor");
}

export async function createSupplier(
  token: string,
  data: SupplierRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Supplier> {
  const response = await fetchFn(`${baseUrl}/suppliers`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify(data),
  });
  return handleSupplierResponse<Supplier>(response, "Falha ao cadastrar fornecedor");
}

export async function updateSupplier(
  token: string,
  id: string,
  data: SupplierRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Supplier> {
  const response = await fetchFn(`${baseUrl}/suppliers/${id}`, {
    method: "PUT",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify(data),
  });
  return handleSupplierResponse<Supplier>(response, "Falha ao atualizar fornecedor");
}

export async function deactivateSupplier(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Supplier> {
  const response = await fetchFn(`${baseUrl}/suppliers/${id}`, {
    method: "DELETE",
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: "application/json",
    },
  });
  return handleSupplierResponse<Supplier>(response, "Falha ao desativar fornecedor");
}
