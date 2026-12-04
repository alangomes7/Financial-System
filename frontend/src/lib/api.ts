import { clearSession, loadSession, refreshSessionApi, saveSession, StoredSession } from "./auth";

export type HealthStatus = "UP" | "DOWN";

export interface BackendHealth {
  status: HealthStatus;
  database: HealthStatus;
  timestamp: string;
}

const DEFAULT_API_URL = "http://localhost:8080/api/v1";

/** Base URL of the versioned backend API, without a trailing slash. */
export function getApiBaseUrl(value: string | undefined = process.env.NEXT_PUBLIC_API_URL): string {
  const url = value?.trim() || DEFAULT_API_URL;
  return url.replace(/\/+$/, "");
}

function isHealthStatus(value: unknown): value is HealthStatus {
  return value === "UP" || value === "DOWN";
}

/** Validates the shape of a `GET /health` response body. */
export function parseBackendHealth(body: unknown): BackendHealth {
  if (typeof body !== "object" || body === null) {
    throw new Error("Resposta de saúde inválida");
  }
  const { status, database, timestamp } = body as Record<string, unknown>;
  if (!isHealthStatus(status) || !isHealthStatus(database) || typeof timestamp !== "string") {
    throw new Error("Resposta de saúde inválida");
  }
  return { status, database, timestamp };
}

/**
 * Calls the backend health endpoint. A 503 response still carries a valid body
 * (database DOWN), so it is parsed rather than treated as a network failure.
 */
export async function fetchBackendHealth(
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
  signal?: AbortSignal,
): Promise<BackendHealth> {
  const response = await fetchFn(`${baseUrl}/health`, {
    headers: { Accept: "application/json" },
    cache: "no-store",
    signal,
  });
  if (!response.ok && response.status !== 503) {
    throw new Error(`Falha ao consultar o backend (HTTP ${response.status})`);
  }
  return parseBackendHealth(await response.json());
}

let inFlightRefresh: Promise<StoredSession | null> | null = null;

export async function refreshStoredSession(
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<StoredSession | null> {
  if (inFlightRefresh) {
    return inFlightRefresh;
  }

  const current = loadSession();
  if (!current?.refreshToken) {
    return null;
  }

  inFlightRefresh = (async () => {
    try {
      const rotated = await refreshSessionApi(current.refreshToken, fetchFn, baseUrl);
      return saveSession(rotated);
    } catch {
      clearSession();
      return null;
    } finally {
      inFlightRefresh = null;
    }
  })();

  return inFlightRefresh;
}

/**
 * Performs an authenticated fetch request, refreshing the access token once on HTTP 401
 * via single-flight refresh token rotation.
 */
export async function authorizedFetch(
  url: string,
  init: RequestInit = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Response> {
  const headers = new Headers(init.headers);
  if (!headers.has("Authorization")) {
    const current = loadSession();
    if (current?.accessToken) {
      headers.set("Authorization", `Bearer ${current.accessToken}`);
    }
  }

  const response = await fetchFn(url, { ...init, headers });
  if (response.status !== 401) {
    return response;
  }

  const refreshed = await refreshStoredSession(fetchFn, baseUrl);
  if (!refreshed?.accessToken) {
    return response;
  }

  const retryHeaders = new Headers(init.headers);
  retryHeaders.set("Authorization", `Bearer ${refreshed.accessToken}`);
  return fetchFn(url, { ...init, headers: retryHeaders });
}
