import { afterEach, describe, expect, it, vi } from "vitest";

import { authorizedFetch, fetchBackendHealth, getApiBaseUrl, parseBackendHealth } from "./api";
import { AUTH_STORAGE_KEY } from "./auth";

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

describe("getApiBaseUrl", () => {
  it("falls back to the local default", () => {
    expect(getApiBaseUrl(undefined)).toBe("http://localhost:8080/api/v1");
    expect(getApiBaseUrl("  ")).toBe("http://localhost:8080/api/v1");
  });

  it("removes trailing slashes", () => {
    expect(getApiBaseUrl("https://api.example.com/api/v1//")).toBe("https://api.example.com/api/v1");
  });
});

describe("parseBackendHealth", () => {
  it("accepts a valid body", () => {
    const body = { status: "UP", database: "UP", timestamp: "2026-11-01T15:00:00Z" };
    expect(parseBackendHealth(body)).toEqual(body);
  });

  it.each([null, "UP", { status: "OK", database: "UP", timestamp: "x" }, { status: "UP", database: "UP" }])(
    "rejects an invalid body: %j",
    (body) => {
      expect(() => parseBackendHealth(body)).toThrow();
    },
  );
});

describe("fetchBackendHealth", () => {
  it("calls the health endpoint and parses the response", async () => {
    const fetchFn = vi.fn().mockResolvedValue(
      jsonResponse({ status: "UP", database: "UP", timestamp: "2026-11-01T15:00:00Z" }),
    );

    const health = await fetchBackendHealth(fetchFn, "http://backend/api/v1");

    expect(fetchFn).toHaveBeenCalledWith("http://backend/api/v1/health", expect.any(Object));
    expect(health.status).toBe("UP");
  });

  it("parses a 503 response reporting the database as down", async () => {
    const fetchFn = vi.fn().mockResolvedValue(
      jsonResponse({ status: "DOWN", database: "DOWN", timestamp: "2026-11-01T15:00:00Z" }, 503),
    );

    const health = await fetchBackendHealth(fetchFn, "http://backend/api/v1");

    expect(health.database).toBe("DOWN");
  });

  it("throws on other HTTP errors", async () => {
    const fetchFn = vi.fn().mockResolvedValue(new Response("", { status: 500 }));

    await expect(fetchBackendHealth(fetchFn, "http://backend/api/v1")).rejects.toThrow("HTTP 500");
  });
});

describe("authorizedFetch", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("refreshes the session once on 401 and retries the request", async () => {
    let stored: Record<string, string> = {
      [AUTH_STORAGE_KEY]: JSON.stringify({
        accessToken: "expired-access",
        refreshToken: "valid-refresh",
        expiresAt: Date.now() - 1000,
        account: {
          id: "acc-1",
          accountType: "COMPANY",
          companyId: "comp-1",
          displayName: "Empresa",
          email: "empresa@example.com",
        },
      }),
    };
    vi.stubGlobal("window", { dispatchEvent: vi.fn() });
    vi.stubGlobal("localStorage", {
      getItem: (k: string) => stored[k] || null,
      setItem: (k: string, v: string) => {
        stored[k] = v;
      },
      removeItem: (k: string) => {
        delete stored[k];
      },
      clear: () => {
        stored = {};
      },
    });

    const fetchFn = vi
      .fn()
      .mockResolvedValueOnce(new Response("", { status: 401 }))
      .mockResolvedValueOnce(
        jsonResponse({
          tokenType: "Bearer",
          accessToken: "fresh-access",
          expiresIn: 900,
          refreshToken: "fresh-refresh",
          account: {
            id: "acc-1",
            accountType: "COMPANY",
            companyId: "comp-1",
            displayName: "Empresa",
            email: "empresa@example.com",
          },
        }),
      )
      .mockResolvedValueOnce(jsonResponse({ ok: true }, 200));

    const res = await authorizedFetch("http://backend/api/v1/company", {}, fetchFn, "http://backend/api/v1");

    expect(res.status).toBe(200);
    expect(fetchFn).toHaveBeenCalledTimes(3);
    expect(fetchFn).toHaveBeenLastCalledWith(
      "http://backend/api/v1/company",
      expect.objectContaining({
        headers: expect.any(Headers),
      }),
    );
  });
});

