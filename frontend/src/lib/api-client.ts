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

export interface UploadOptions {
  method?: "POST" | "PUT";
  onProgress?: (percent: number) => void;
  skipRefresh?: boolean;
}

export async function apiUpload<T>(
  path: string,
  formData: FormData,
  options: UploadOptions = {}
): Promise<T> {
  const { method = "POST", onProgress, skipRefresh = false } = options;
  const session = getStoredSession();
  const url = buildUrl(path);

  const sendWithXhr = () =>
    new Promise<{ status: number; headers: string; body: string }>((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      xhr.open(method, url, true);
      xhr.setRequestHeader("Accept", "application/json");
      const desktopToken = getDesktopApiToken();
      if (desktopToken) {
        xhr.setRequestHeader("X-Desktop-Token", desktopToken);
      }
      if (session?.accessToken) {
        xhr.setRequestHeader("Authorization", `Bearer ${session.accessToken}`);
      }
      if (onProgress) {
        xhr.upload.onprogress = (event) => {
          if (event.lengthComputable && event.total > 0) {
            onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)));
          }
        };
      }
      xhr.onload = () => {
        resolve({
          status: xhr.status,
          headers: xhr.getAllResponseHeaders(),
          body: xhr.responseText || "",
        });
      };
      xhr.onerror = () => {
        reject(new ApiError(0, "Unable to reach the Financial System service.", []));
      };
      xhr.send(formData);
    });

  let result: { status: number; headers: string; body: string };
  try {
    result = await sendWithXhr();
  } catch (err) {
    backendUnavailableListener?.(true);
    throw err;
  }

  backendUnavailableListener?.(false);

  if (result.status === 401 && !skipRefresh && session?.refreshToken) {
    const refreshed = await refreshSession(session);
    if (refreshed) {
      return apiUpload<T>(path, formData, { ...options, skipRefresh: true });
    }
    unauthorizedListener?.();
  }

  if (result.status < 200 || result.status >= 300) {
    if (result.status === 401 && unauthorizedListener) {
      saveStoredSession(null);
      unauthorizedListener();
    }
    try {
      const parsed = JSON.parse(result.body) as Partial<ApiErrorResponse>;
      throw new ApiError(
        result.status,
        parsed.message || parsed.error || `HTTP ${result.status}`,
        parsed.fieldErrors || []
      );
    } catch (err) {
      if (err instanceof ApiError) throw err;
      throw new ApiError(result.status, result.body || `HTTP ${result.status}`);
    }
  }

  if (!result.body) {
    return undefined as T;
  }
  return JSON.parse(result.body) as T;
}

export interface BlobFetchResult {
  blob: Blob;
  contentType: string;
  fileName: string | null;
}

function parseContentDispositionFileName(headerValue: string | null): string | null {
  if (!headerValue) return null;
  const utf8Match = /filename\*=UTF-8''([^;\s]+)/i.exec(headerValue);
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1]);
    } catch {
      return utf8Match[1];
    }
  }
  const quotedMatch = /filename="([^"]+)"/i.exec(headerValue);
  if (quotedMatch?.[1]) return quotedMatch[1];
  const plainMatch = /filename=([^;\s]+)/i.exec(headerValue);
  return plainMatch?.[1] || null;
}

export async function apiFetchBlob(
  path: string,
  options: {
    query?: Record<string, string | number | boolean | undefined | null>;
    skipRefresh?: boolean;
  } = {}
): Promise<BlobFetchResult> {
  const { query, skipRefresh = false } = options;
  const session = getStoredSession();
  const headers = withDesktopHeaders({});
  if (session?.accessToken) {
    headers["Authorization"] = `Bearer ${session.accessToken}`;
  }

  const url = buildUrl(path, query);
  let response: Response;
  try {
    response = await fetch(url, { method: "GET", headers });
  } catch {
    backendUnavailableListener?.(true);
    throw new ApiError(0, "Unable to reach the Financial System service.", []);
  }

  backendUnavailableListener?.(false);

  if (response.status === 401 && !skipRefresh && session?.refreshToken) {
    const refreshed = await refreshSession(session);
    if (refreshed) {
      return apiFetchBlob(path, { ...options, skipRefresh: true });
    }
    unauthorizedListener?.();
  }

  if (!response.ok) {
    if (response.status === 401 && unauthorizedListener) {
      saveStoredSession(null);
      unauthorizedListener();
    }
    throw await parseErrorResponse(response);
  }

  const blob = await response.blob();
  const contentType = response.headers.get("content-type") || blob.type || "application/octet-stream";
  const fileName = parseContentDispositionFileName(response.headers.get("content-disposition"));
  return { blob, contentType, fileName };
}

export function triggerBrowserDownload(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
