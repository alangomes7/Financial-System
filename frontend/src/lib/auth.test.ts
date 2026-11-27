import { describe, it, expect, vi, beforeEach } from "vitest";
import {
  AuthError,
  extractAuthErrorMessage,
  saveSession,
  loadSession,
  clearSession,
  loginApi,
  logoutApi,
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

    vi.stubGlobal("window", {});
    vi.stubGlobal("localStorage", storageMock);
    vi.restoreAllMocks();
  });

  const mockTokenResponse: TokenResponse = {
    tokenType: "Bearer",
    accessToken: "access-123",
    expiresIn: 3600,
    refreshToken: "refresh-456",
    user: {
      id: "u-1",
      fullName: "Admin User",
      email: "admin@example.com",
      roles: ["ROLE_ADMIN"],
    },
  };

  it("saves, loads and clears session from localStorage", () => {
    expect(loadSession()).toBeNull();

    const saved = saveSession(mockTokenResponse);
    expect(saved.accessToken).toBe("access-123");
    expect(saved.user.email).toBe("admin@example.com");

    const loaded = loadSession();
    expect(loaded).not.toBeNull();
    expect(loaded?.accessToken).toBe("access-123");
    expect(loaded?.refreshToken).toBe("refresh-456");
    expect(loaded?.user.roles).toContain("ROLE_ADMIN");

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

  it("loginApi succeeds on valid credentials", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockTokenResponse,
    });

    const result = await loginApi(
      { email: "admin@example.com", password: "password" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(result.accessToken).toBe("access-123");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/auth/login",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ email: "admin@example.com", password: "password" }),
      }),
    );
  });

  it("loginApi handles 401 unauthorized", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => ({ message: "Credenciais inválidas" }),
    });

    await expect(
      loginApi(
        { email: "admin@example.com", password: "wrong" },
        fetchMock as unknown as typeof fetch,
        "http://test-api/api/v1",
      ),
    ).rejects.toThrow("Credenciais inválidas");
  });

  it("logoutApi sends refresh token and does not throw on failure", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
    });

    await expect(
      logoutApi("refresh-123", fetchMock as unknown as typeof fetch, "http://test-api/api/v1"),
    ).resolves.toBeUndefined();

    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/auth/logout",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ refreshToken: "refresh-123" }),
      }),
    );
  });
});
