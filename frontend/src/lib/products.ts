import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";

export type ProductKind = "PRODUCT" | "SERVICE";

export interface Product {
  id: string;
  name: string;
  quantity: string;
  price: string;
  active: boolean;
  createdAt: string;
  updatedAt: string | null;
}

export interface ProductRequest {
  name: string;
  quantity: string;
  price: string;
}

export interface InvoiceLineImportItemRequest {
  kind: ProductKind;
  code?: string | null;
  description: string;
  ncm?: string | null;
  cstCsosn?: string | null;
  cfop?: string | null;
  unit?: string | null;
  quantity?: string | null;
  unitPrice?: string | null;
  totalPrice?: string | null;
  discount?: string | null;
  icmsBase?: string | null;
  icmsValue?: string | null;
  ipiValue?: string | null;
  issqnBase?: string | null;
  issqnValue?: string | null;
}

export interface InventoryMovement {
  id: string;
  productId: string;
  quantityDelta: string;
  reason: string;
  actorId: string;
  occurredAt: string;
}

export interface InvoiceLineItem {
  id: string;
  productId: string;
  kind: ProductKind;
  code: string | null;
  description: string;
  ncm: string | null;
  cstCsosn: string | null;
  cfop: string | null;
  unit: string | null;
  quantity: string | null;
  unitPrice: string | null;
  totalPrice: string | null;
  discount: string | null;
  icmsBase: string | null;
  icmsValue: string | null;
  ipiValue: string | null;
  issqnBase: string | null;
  issqnValue: string | null;
  actorId: string;
  importedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface FetchProductsParams {
  search?: string;
  active?: boolean;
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

export async function fetchProducts(
  token: string,
  params: FetchProductsParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<Product>> {
  const query = new URLSearchParams();
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.active !== undefined) query.set("active", String(params.active));
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const queryString = query.toString();
  const url = `${baseUrl}/products${queryString ? `?${queryString}` : ""}`;
  const response = await authorizedFetch(
    url,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<Product>>(response, "Falha ao listar produtos e serviços");
}

export async function fetchProductById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Product> {
  const response = await authorizedFetch(
    `${baseUrl}/products/${id}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Product>(response, "Falha ao carregar item");
}

export async function createProduct(
  token: string,
  data: ProductRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Product> {
  const response = await authorizedFetch(
    `${baseUrl}/products`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Product>(response, "Falha ao cadastrar item");
}

export async function updateProduct(
  token: string,
  id: string,
  data: ProductRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Product> {
  const response = await authorizedFetch(
    `${baseUrl}/products/${id}`,
    {
      method: "PUT",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Product>(response, "Falha ao atualizar item");
}

export async function deactivateProduct(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Product> {
  const response = await authorizedFetch(
    `${baseUrl}/products/${id}`,
    {
      method: "DELETE",
      headers: authHeaders(token),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Product>(response, "Falha ao desativar item");
}

export async function fetchInventoryMovements(
  token: string,
  productId: string,
  page = 0,
  size = 20,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<InventoryMovement>> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await authorizedFetch(
    `${baseUrl}/products/${productId}/movements?${query.toString()}`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<InventoryMovement>>(
    response,
    "Falha ao carregar movimentações de estoque",
  );
}

export async function createInventoryMovement(
  token: string,
  productId: string,
  quantityDelta: string,
  reason: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<InventoryMovement> {
  const response = await authorizedFetch(
    `${baseUrl}/products/${productId}/movements`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ quantityDelta, reason }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<InventoryMovement>(response, "Falha ao registrar movimentação");
}

export async function importInvoiceLines(
  token: string,
  items: InvoiceLineImportItemRequest[],
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<InvoiceLineItem[]> {
  const response = await authorizedFetch(
    `${baseUrl}/products/invoice-lines`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify({ items }),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<InvoiceLineItem[]>(response, "Falha ao importar itens da nota fiscal");
}

export async function fetchInvoiceLines(
  token: string,
  productId: string,
  page = 0,
  size = 20,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<InvoiceLineItem>> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await authorizedFetch(
    `${baseUrl}/products/${productId}/invoice-lines?${query.toString()}`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<InvoiceLineItem>>(
    response,
    "Falha ao carregar itens de nota fiscal importados",
  );
}
