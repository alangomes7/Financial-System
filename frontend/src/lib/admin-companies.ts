import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./customers";

export interface AdminCompany {
  id: string;
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail: string | null;
  contactPhone: string | null;
  contactAddress: string | null;
  loginEmail: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string | null;
  deactivatedAt: string | null;
}

export interface AdminCompanyCreateRequest {
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail?: string | null;
  contactPhone?: string | null;
  contactAddress?: string | null;
  loginEmail: string;
  password: string;
}

export interface AdminCompanyUpdateRequest {
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail?: string | null;
  contactPhone?: string | null;
  contactAddress?: string | null;
  loginEmail: string;
}

export interface FetchAdminCompaniesParams {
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
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore invalid json
    }
    throw new AuthError(payload?.message || fallbackMessage, response.status, payload);
  }
  return (await response.json()) as T;
}

export async function fetchAdminCompanies(
  token: string,
  params: FetchAdminCompaniesParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<AdminCompany>> {
  const query = new URLSearchParams();
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.active !== undefined) query.set("active", String(params.active));
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const qs = query.toString();
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies${qs ? `?${qs}` : ""}`,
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
  return handleResponse<PageResponse<AdminCompany>>(response, "Falha ao listar empresas.");
}

export async function createAdminCompany(
  token: string,
  request: AdminCompanyCreateRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AdminCompany> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(request),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AdminCompany>(response, "Falha ao cadastrar empresa.");
}

export async function updateAdminCompany(
  token: string,
  id: string,
  request: AdminCompanyUpdateRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AdminCompany> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies/${id}`,
    {
      method: "PUT",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(request),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AdminCompany>(response, "Falha ao atualizar empresa.");
}

export async function activateAdminCompany(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AdminCompany> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies/${id}/activate`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AdminCompany>(response, "Falha ao ativar empresa.");
}

export async function deactivateAdminCompany(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AdminCompany> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies/${id}/deactivate`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<AdminCompany>(response, "Falha ao desativar empresa.");
}

export async function resetAdminCompanyPassword(
  token: string,
  id: string,
  password: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<void> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/companies/${id}/reset-password`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ password }),
    },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore invalid json
    }
    throw new AuthError(payload?.message || "Falha ao redefinir a senha.", response.status, payload);
  }
}
