import { getApiBaseUrl } from "./api";

export interface AuthenticatedUser {
  id: string;
  fullName: string;
  email: string;
  roles: string[];
}

export interface TokenResponse {
  tokenType: string;
  accessToken: string;
  expiresIn: number;
  refreshToken: string;
  user: AuthenticatedUser;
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

const AUTH_STORAGE_KEY = "financial_auth_session";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  expiresAt: number; // timestamp in epoch ms
  user: AuthenticatedUser;
}

export function saveSession(tokenResponse: TokenResponse): StoredSession {
  const session: StoredSession = {
    accessToken: tokenResponse.accessToken,
    refreshToken: tokenResponse.refreshToken,
    expiresAt: Date.now() + tokenResponse.expiresIn * 1000,
    user: tokenResponse.user,
  };

  if (typeof window !== "undefined") {
    localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
  }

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
    if (!session || !session.accessToken || !session.refreshToken || !session.user) {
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
}

/** Extracts user-friendly error messages from backend ApiErrorResponse */
export function extractAuthErrorMessage(error: unknown): string {
  if (error instanceof AuthError) {
    if (error.status === 401) {
      return error.message || "E-mail ou senha incorretos.";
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

export async function loginApi(
  credentials: { email: string; password: string },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<TokenResponse> {
  let response: Response;
  try {
    response = await fetchFn(`${baseUrl}/auth/login`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(credentials),
    });
  } catch {
    throw new AuthError(
      "Não foi possível conectar ao servidor. Verifique sua conexão.",
      0,
    );
  }

  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = await response.json();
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

  const data = (await response.json()) as TokenResponse;
  return data;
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
    // Logout from backend can fail silently or log, but local session must still clear
  }
}
