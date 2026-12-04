import { getApiBaseUrl } from "./api";

export type AccountType = "SYSTEM_ADMINISTRATOR" | "COMPANY";

export interface AuthenticatedAccount {
  id: string;
  accountType: AccountType;
  companyId: string | null;
  displayName: string;
  email: string;
}

export interface TokenResponse {
  tokenType: string;
  accessToken: string;
  expiresIn: number;
  refreshToken: string;
  account: AuthenticatedAccount;
}

export interface ApiErrorPayload {
  timestamp?: string;
  status?: number;
  error?: string;
  message?: string;
  path?: string;
  validationErrors?: Record<string, string>;
}

export class AuthError extends Error {
  public status: number;
  public details?: ApiErrorPayload;

  constructor(message: string, status: number = 400, details?: ApiErrorPayload) {
    super(message);
    this.name = "AuthError";
    this.status = status;
    this.details = details;
  }
}

export const AUTH_STORAGE_KEY = "financial_auth_session";
export const AUTH_SESSION_UPDATED_EVENT = "financial_auth_session_updated";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  expiresAt: number;
  account: AuthenticatedAccount;
}

function isValidAccountType(value: unknown): value is AccountType {
  return value === "SYSTEM_ADMINISTRATOR" || value === "COMPANY";
}

function emitSessionUpdated(session: StoredSession | null): void {
  if (typeof window !== "undefined" && typeof window.dispatchEvent === "function") {
    try {
      window.dispatchEvent(new CustomEvent(AUTH_SESSION_UPDATED_EVENT, { detail: session }));
    } catch {
      // Ignore environments without CustomEvent
    }
  }
}

export function saveSession(tokenResponse: TokenResponse): StoredSession {
  const session: StoredSession = {
    accessToken: tokenResponse.accessToken,
    refreshToken: tokenResponse.refreshToken,
    expiresAt: Date.now() + tokenResponse.expiresIn * 1000,
    account: tokenResponse.account,
  };

  if (typeof window !== "undefined") {
    localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
  }
  emitSessionUpdated(session);

  return session;
}

export function loadSession(): StoredSession | null {
  if (typeof window === "undefined") {
    return null;
  }
  const raw = localStorage.getItem(AUTH_STORAGE_KEY);
  if (!raw) {
    return null;
  }
  try {
    const session = JSON.parse(raw) as StoredSession;
    if (
      !session ||
      !session.accessToken ||
      !session.refreshToken ||
      !session.account ||
      !isValidAccountType(session.account.accountType)
    ) {
      localStorage.removeItem(AUTH_STORAGE_KEY);
      return null;
    }
    if (session.account.accountType === "COMPANY" && !session.account.companyId) {
      localStorage.removeItem(AUTH_STORAGE_KEY);
      return null;
    }
    return session;
  } catch {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    return null;
  }
}

export function clearSession(): void {
  if (typeof window !== "undefined") {
    localStorage.removeItem(AUTH_STORAGE_KEY);
  }
  emitSessionUpdated(null);
}

/** Extracts user-friendly error messages from backend ApiErrorResponse */
export function extractAuthErrorMessage(error: unknown): string {
  if (error instanceof AuthError) {
    if (error.status === 401) {
      return error.message || "E-mail ou senha incorretos.";
    }
    if (error.status === 403) {
      return error.message || "Você não tem permissão para realizar esta ação.";
    }
    if (error.status === 429) {
      return "Muitas tentativas de acesso. Por favor, aguarde alguns instantes.";
    }
    if (error.details?.validationErrors) {
      const messages = Object.values(error.details.validationErrors);
      if (messages.length > 0) {
        return messages[0];
      }
    }
    if (error.message) {
      return error.message;
    }
  }

  if (error instanceof Error && error.message) {
    if (error.message.includes("Failed to fetch") || error.message.includes("NetworkError")) {
      return "Não foi possível conectar ao servidor. Verifique sua conexão.";
    }
    return error.message;
  }

  return "Ocorreu um erro inesperado. Tente novamente.";
}

async function postAuthEndpoint(
  endpoint: string,
  body: Record<string, unknown>,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<TokenResponse> {
  let response: Response;
  try {
    response = await fetchFn(`${baseUrl}${endpoint}`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(body),
    });
  } catch {
    throw new AuthError("Não foi possível conectar ao servidor. Verifique sua conexão.", 0);
  }

  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // response without json
    }

    if (response.status === 401) {
      throw new AuthError(payload?.message || "E-mail ou senha incorretos.", 401, payload);
    }

    if (response.status === 429) {
      throw new AuthError(
        payload?.message || "Muitas tentativas. Tente novamente mais tarde.",
        429,
        payload,
      );
    }

    const message = payload?.message || `Falha na autenticação (HTTP ${response.status})`;
    throw new AuthError(message, response.status, payload);
  }

  return (await response.json()) as TokenResponse;
}

export async function loginCompanyApi(
  credentials: { email: string; password: string },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<TokenResponse> {
  return postAuthEndpoint("/auth/company/login", credentials, fetchFn, baseUrl);
}

export async function loginAdminApi(
  credentials: { email: string; password: string },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<TokenResponse> {
  return postAuthEndpoint("/auth/admin/login", credentials, fetchFn, baseUrl);
}

export async function refreshSessionApi(
  refreshToken: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<TokenResponse> {
  return postAuthEndpoint("/auth/refresh", { refreshToken }, fetchFn, baseUrl);
}

export async function logoutApi(
  refreshToken: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<void> {
  try {
    await fetchFn(`${baseUrl}/auth/logout`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ refreshToken }),
    });
  } catch {
    // Local session must still clear
  }
}
