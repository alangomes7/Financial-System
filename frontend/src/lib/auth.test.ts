import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  AUTH_STORAGE_KEY,
  AuthError,
  clearSession,
  extractAuthErrorMessage,
  loadSession,
  loginAdminApi,
  loginCompanyApi,
  logoutApi,
  refreshSessionApi,
  saveSession,
  TokenResponse,
} from "./auth";

describe("auth module", () => {
  let mockStorage: Record<string, string> = {};

  beforeEach(() => {
    mockStorage = {};
    const storageMock = {
      getItem: (key: string) => mockStorage[key] || null,
      setItem: (key: string, value: string) => {
        mockStorage[key] = value;
      },
      removeItem: (key: string) => {
        delete mockStorage[key];
      },
      clear: () => {
        mockStorage = {};
      },
    };

    vi.stubGlobal("window", { dispatchEvent: vi.fn() });
    vi.stubGlobal("localStorage", storageMock);
    vi.restoreAllMocks();
  });

  const mockCompanyTokenResponse: TokenResponse = {
    tokenType: "Bearer",
    accessToken: "access-company-123",
    expiresIn: 900,
    refreshToken: "refresh-company-456",
    account: {
      id: "acc-company-1",
      accountType: "COMPANY",
      companyId: "comp-1",
      displayName: "Empresa Alpha",
      email: "alpha@empresa.com.br",
    },
  };

  const mockAdminTokenResponse: TokenResponse = {
    tokenType: "Bearer",
    accessToken: "access-admin-123",
    expiresIn: 900,
    refreshToken: "refresh-admin-456",
    account: {
      id: "acc-admin-1",
      accountType: "SYSTEM_ADMINISTRATOR",
      companyId: null,
      displayName: "Admin Plataforma",
      email: "admin@plataforma.com.br",
    },
  };

  it("saves, loads and clears account session and discards legacy sessions", () => {
    expect(loadSession()).toBeNull();

    saveSession(mockCompanyTokenResponse);
    const loaded = loadSession();
    expect(loaded).not.toBeNull();
    expect(loaded?.accessToken).toBe("access-company-123");
    expect(loaded?.account.accountType).toBe("COMPANY");
    expect(loaded?.account.companyId).toBe("comp-1");

    // Legacy shape with `user` instead of `account` is discarded
    mockStorage[AUTH_STORAGE_KEY] = JSON.stringify({
      accessToken: "old",
      refreshToken: "old-r",
      expiresAt: Date.now() + 1000,
      user: { id: "u1", roles: ["ADMINISTRATOR"] },
    });
    expect(loadSession()).toBeNull();
    expect(mockStorage[AUTH_STORAGE_KEY]).toBeUndefined();

    saveSession(mockAdminTokenResponse);
    expect(loadSession()?.account.accountType).toBe("SYSTEM_ADMINISTRATOR");
    clearSession();
    expect(loadSession()).toBeNull();
  });

  it("extracts error messages safely for various error scenarios", () => {
    expect(extractAuthErrorMessage(new AuthError("E-mail ou senha incorretos.", 401))).toBe(
      "E-mail ou senha incorretos.",
    );

    expect(extractAuthErrorMessage(new AuthError("Limite excedido", 429))).toBe(
      "Muitas tentativas de acesso. Por favor, aguarde alguns instantes.",
    );

    const validationErr = new AuthError("Validation failed", 400, {
      validationErrors: { email: "E-mail inválido" },
    });
    expect(extractAuthErrorMessage(validationErr)).toBe("E-mail inválido");

    expect(extractAuthErrorMessage(new Error("Failed to fetch"))).toBe(
      "Não foi possível conectar ao servidor. Verifique sua conexão.",
    );

    expect(extractAuthErrorMessage(null)).toBe("Ocorreu um erro inesperado. Tente novamente.");
  });

  it("calls company and admin login endpoints separately", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => mockCompanyTokenResponse,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => mockAdminTokenResponse,
      });

    const companyRes = await loginCompanyApi(
      { email: "alpha@empresa.com.br", password: "CompanyPassword123!" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(companyRes.account.accountType).toBe("COMPANY");
    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      "http://test-api/api/v1/auth/company/login",
      expect.objectContaining({ method: "POST" }),
    );

    const adminRes = await loginAdminApi(
      { email: "admin@plataforma.com.br", password: "AdminPassword123!" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(adminRes.account.accountType).toBe("SYSTEM_ADMINISTRATOR");
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "http://test-api/api/v1/auth/admin/login",
      expect.objectContaining({ method: "POST" }),
    );
  });

  it("refreshes session and handles 401/logout gracefully", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => mockCompanyTokenResponse,
      })
      .mockResolvedValueOnce({
        ok: false,
        status: 401,
        json: async () => ({ message: "Credenciais inválidas" }),
      })
      .mockResolvedValueOnce({ ok: true, status: 204 });

    const refreshed = await refreshSessionApi(
      "refresh-old",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(refreshed.accessToken).toBe("access-company-123");

    await expect(
      loginCompanyApi(
        { email: "alpha@empresa.com.br", password: "wrong" },
        fetchMock as unknown as typeof fetch,
        "http://test-api/api/v1",
      ),
    ).rejects.toThrow("Credenciais inválidas");

    await expect(
      logoutApi("refresh-123", fetchMock as unknown as typeof fetch, "http://test-api/api/v1"),
    ).resolves.toBeUndefined();
  });
});
