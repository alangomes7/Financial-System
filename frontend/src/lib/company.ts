import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";

export interface CompanySettings {
  id: string;
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail: string | null;
  contactPhone: string | null;
  contactAddress: string | null;
}

export interface CompanySettingsRequest {
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail?: string | null;
  contactPhone?: string | null;
  contactAddress?: string | null;
}

async function handleResponse(response: Response, fallbackMessage: string): Promise<CompanySettings> {
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore
    }
    throw new AuthError(payload?.message || fallbackMessage, response.status, payload);
  }
  return (await response.json()) as CompanySettings;
}

export async function fetchCompanySettings(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<CompanySettings> {
  const response = await authorizedFetch(
    `${baseUrl}/company`,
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
  return handleResponse(response, "Falha ao carregar os dados da empresa.");
}

export async function updateCompanySettings(
  token: string,
  request: CompanySettingsRequest,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<CompanySettings> {
  const response = await authorizedFetch(
    `${baseUrl}/company`,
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
  return handleResponse(response, "Falha ao atualizar os dados da empresa.");
}
