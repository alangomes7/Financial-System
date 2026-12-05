import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";

export interface AdminWhatsAppRequirement {
  key: string;
  label: string;
  configured: boolean;
  status: "CONFIGURED" | "MISSING" | "INVALID_FORMAT" | string;
  envVarName: string;
  description: string;
}

export interface AdminWhatsAppPlatformStatus {
  platformReady: boolean;
  platformConfigured: boolean;
  metaAppIdConfigured: boolean;
  metaAppSecretConfigured: boolean;
  embeddedSignupEnabled: boolean;
  embeddedSignupConfigIdConfigured: boolean;
  webhookConfigured: boolean;
  webhookVerifyTokenConfigured: boolean;
  tokenEncryptionConfigured: boolean;
  tokenEncryptionStatus: "CONFIGURED" | "MISSING" | "INVALID_FORMAT" | string;
  graphApiVersion: string;
  webhookCallbackPath: string;
  connectedCompaniesCount: number;
  requirements: AdminWhatsAppRequirement[];
}

export async function fetchAdminWhatsAppPlatformStatus(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<AdminWhatsAppPlatformStatus> {
  const response = await authorizedFetch(
    `${baseUrl}/admin/platform/whatsapp/status`,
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
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore non-JSON
    }
    throw new AuthError(
      payload?.message || `Falha ao consultar configuração do provedor WhatsApp (HTTP ${response.status})`,
      response.status,
      payload,
    );
  }
  return (await response.json()) as AdminWhatsAppPlatformStatus;
}
