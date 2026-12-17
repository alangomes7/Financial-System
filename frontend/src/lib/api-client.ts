import type {
  AccountType,
  ApiErrorResponse,
  AuthTokenResponse,
  FieldValidationError,
} from "@/types/api";
import { getApiBaseUrl, getDesktopApiToken } from "./desktop-runtime";

export const AUTH_STORAGE_KEY = "financial_auth_session";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  accountType: AccountType;
  accountId: string;
  companyId: string | null;
  email: string;
}

export class ApiError extends Error {
  status: number;
  fieldErrors: FieldValidationError[];

  constructor(status: number, message: string, fieldErrors: FieldValidationError[] = []) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.fieldErrors = fieldErrors;
  }

  getFieldErrorMap(): Record<string, string> {
    const map: Record<string, string> = {};
    for (const err of this.fieldErrors) {
      if (err.field && !map[err.field]) {
        map[err.field] = err.message;
      }
    }
    return map;
  }
}

export function getStoredSession(): StoredSession | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (!parsed.accessToken || !parsed.refreshToken || !parsed.accountType) {
      return null;
    }
    return parsed as StoredSession;
  } catch {
    return null;
  }
}

export function saveStoredSession(session: StoredSession | null): void {
  if (typeof window === "undefined") return;
  try {
    if (!session) {
      localStorage.removeItem(AUTH_STORAGE_KEY);
    } else {
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
    }
  } catch {
    // ignore storage quota errors
  }
}

export function authTokenToStoredSession(res: AuthTokenResponse): StoredSession {
  return {
    accessToken: res.accessToken,
    refreshToken: res.refreshToken,
    accountType: res.accountType,
    accountId: res.accountId,
    companyId: res.companyId,
    email: res.email,
  };
}

let unauthorizedListener: (() => void) | null = null;
let backendUnavailableListener: ((unavailable: boolean) => void) | null = null;

export function setUnauthorizedListener(listener: (() => void) | null): void {
  unauthorizedListener = listener;
}

export function setBackendUnavailableListener(
  listener: ((unavailable: boolean) => void) | null
): void {
  backendUnavailableListener = listener;
}

function withDesktopHeaders(headers: Record<string, string>): Record<string, string> {
  const desktopToken = getDesktopApiToken();
  if (desktopToken) {
    headers["X-Desktop-Token"] = desktopToken;
  }
  return headers;
}

let refreshPromise: Promise<StoredSession | null> | null = null;

async function refreshSession(current: StoredSession): Promise<StoredSession | null> {
  if (refreshPromise) return refreshPromise;

  const refreshPath =
    current.accountType === "SYSTEM_ADMIN" ? "/api/admin/auth/refresh" : "/api/auth/refresh";

  refreshPromise = (async () => {
    try {
      const response = await fetch(`${getApiBaseUrl()}${refreshPath}`, {
        method: "POST",
        headers: withDesktopHeaders({
          "Content-Type": "application/json",
          Accept: "application/json",
        }),
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });

      backendUnavailableListener?.(false);

      if (!response.ok) {
        saveStoredSession(null);
        return null;
      }

      const data = (await response.json()) as AuthTokenResponse;
      const updated = authTokenToStoredSession(data);
      saveStoredSession(updated);
      return updated;
    } catch {
      backendUnavailableListener?.(true);
      return null;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  query?: Record<string, string | number | boolean | undefined | null>;
  skipAuth?: boolean;
  skipRefresh?: boolean;
}

export function buildUrl(
  path: string,
  query?: Record<string, string | number | boolean | undefined | null>
): string {
  const url = `${getApiBaseUrl()}${path.startsWith("/") ? path : `/${path}`}`;
  if (!query) return url;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== "") {
      params.append(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `${url}?${qs}` : url;
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  try {
    const contentType = response.headers.get("content-type") || "";
    if (contentType.includes("application/json")) {
      const data = (await response.json()) as Partial<ApiErrorResponse>;
      return new ApiError(
        response.status,
        data.message || data.error || `HTTP ${response.status}`,
        data.fieldErrors || []
      );
    }
    const text = await response.text();
    return new ApiError(response.status, text || `HTTP ${response.status}`);
  } catch {
    return new ApiError(response.status, `HTTP ${response.status}`);
  }
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, query, skipAuth = false, skipRefresh = false } = options;

  const session = skipAuth ? null : getStoredSession();
  const headers = withDesktopHeaders({
    Accept: "application/json",
  });

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  if (session?.accessToken) {
    headers["Authorization"] = `Bearer ${session.accessToken}`;
  }

  const url = buildUrl(path, query);
  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    backendUnavailableListener?.(true);
    throw new ApiError(0, "Unable to reach the Financial System service.", []);
  }

  backendUnavailableListener?.(false);

  if (response.status === 401 && !skipAuth && !skipRefresh && session?.refreshToken) {
    const refreshed = await refreshSession(session);
    if (refreshed) {
      return apiRequest<T>(path, { ...options, skipRefresh: true });
    }
    if (unauthorizedListener) {
      unauthorizedListener();
    }
  }

  if (!response.ok) {
    if (response.status === 401 && !skipAuth && unauthorizedListener) {
      saveStoredSession(null);
      unauthorizedListener();
    }
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const contentLength = response.headers.get("content-length");
  if (contentLength === "0") {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}
