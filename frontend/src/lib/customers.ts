import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";

export interface Customer {
  id: string;
  colaborador: string | null;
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
}

export interface CustomerRequest {
  colaborador: string;
  numeroContato: string;
  cpf: string;
  rg: string;
  emailGoogleDrive: string;
  cep: string;
  rua: string;
  numeroEndereco: string;
  complemento?: string | null;
  bairro: string;
  cidade: string;
  uf: string;
  ctf?: string | null;
  criatorio?: string | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface FetchCustomersParams {
  search?: string;
  active?: boolean;
  page?: number;
  size?: number;
  sort?: string;
}

async function handleApiResponse<T>(response: Response, fallbackMessage: string): Promise<T> {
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

export async function fetchCustomers(
  token: string,
  params: FetchCustomersParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<Customer>> {
  const query = new URLSearchParams();
  if (params.search && params.search.trim()) {
    query.set("search", params.search.trim());
  }
  if (params.active !== undefined) {
    query.set("active", String(params.active));
  }
  if (params.page !== undefined) {
    query.set("page", String(params.page));
  }
  if (params.size !== undefined) {
    query.set("size", String(params.size));
  }
  if (params.sort) {
    query.set("sort", params.sort);
  }

  const queryString = query.toString();
  const url = `${baseUrl}/customers${queryString ? `?${queryString}` : ""}`;

  const response = await authorizedFetch(
    url,
    {
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );

  return handleApiResponse<PageResponse<Customer>>(response, "Falha ao listar clientes");
}

export async function fetchCustomerById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Customer> {
  const response = await authorizedFetch(
    `${baseUrl}/customers/${id}`,
    {
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );

  return handleApiResponse<Customer>(response, "Falha ao carregar cliente");
}

export async function createCustomer(
  token: string,
  data: CustomerRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Customer> {
  const response = await authorizedFetch(
    `${baseUrl}/customers`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );

  return handleApiResponse<Customer>(response, "Falha ao cadastrar cliente");
}

export async function updateCustomer(
  token: string,
  id: string,
  data: CustomerRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Customer> {
  const response = await authorizedFetch(
    `${baseUrl}/customers/${id}`,
    {
      method: "PUT",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(data),
    },
    fetchFn,
    baseUrl,
  );

  return handleApiResponse<Customer>(response, "Falha ao atualizar cliente");
}

export async function deactivateCustomer(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Customer> {
  const response = await authorizedFetch(
    `${baseUrl}/customers/${id}`,
    {
      method: "DELETE",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
    },
    fetchFn,
    baseUrl,
  );

  return handleApiResponse<Customer>(response, "Falha ao desativar cliente");
}
