"use client";

import React, { createContext, useContext, useEffect, useState, useCallback } from "react";
import { useRouter } from "next/navigation";
import { toast } from "react-toastify";
import {
  AccountType,
  AuthenticatedAccount,
  AUTH_SESSION_UPDATED_EVENT,
  StoredSession,
  loadSession,
  saveSession,
  clearSession,
  loginCompanyApi,
  loginAdminApi,
  logoutApi,
  extractAuthErrorMessage,
} from "./auth";
import { refreshStoredSession } from "./api";

interface AuthContextValue {
  account: AuthenticatedAccount | null;
  accountType: AccountType | null;
  token: string | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  loginCompany: (email: string, password: string, redirectTo?: string) => Promise<boolean>;
  loginAdmin: (email: string, password: string, redirectTo?: string) => Promise<boolean>;
  refreshAuth: () => Promise<string | null>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<StoredSession | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const router = useRouter();

  useEffect(() => {
    let active = true;

    async function hydrate() {
      try {
        const existing = loadSession();
        if (!existing) {
          return;
        }
        if (existing.expiresAt <= Date.now() + 5_000) {
          const refreshed = await refreshStoredSession();
          if (active) {
            setSession(refreshed);
          }
        } else if (active) {
          setSession(existing);
        }
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    const onSessionUpdated = (event: Event) => {
      const custom = event as CustomEvent<StoredSession | null>;
      setSession(custom.detail ?? loadSession());
    };

    window.addEventListener(AUTH_SESSION_UPDATED_EVENT, onSessionUpdated);
    void hydrate();

    return () => {
      active = false;
      window.removeEventListener(AUTH_SESSION_UPDATED_EVENT, onSessionUpdated);
    };
  }, []);

  const loginCompany = useCallback(
    async (email: string, password: string, redirectTo?: string): Promise<boolean> => {
      try {
        const tokenResponse = await loginCompanyApi({ email, password });
        const saved = saveSession(tokenResponse);
        setSession(saved);
        toast.success(`Bem-vindo, ${saved.account.displayName}!`);
        router.push(redirectTo || "/");
        return true;
      } catch (err) {
        toast.error(extractAuthErrorMessage(err));
        return false;
      }
    },
    [router],
  );

  const loginAdmin = useCallback(
    async (email: string, password: string, redirectTo?: string): Promise<boolean> => {
      try {
        const tokenResponse = await loginAdminApi({ email, password });
        const saved = saveSession(tokenResponse);
        setSession(saved);
        toast.success(`Bem-vindo, ${saved.account.displayName}!`);
        router.push(redirectTo || "/admin/companies");
        return true;
      } catch (err) {
        toast.error(extractAuthErrorMessage(err));
        return false;
      }
    },
    [router],
  );

  const refreshAuth = useCallback(async (): Promise<string | null> => {
    const refreshed = await refreshStoredSession();
    setSession(refreshed);
    return refreshed?.accessToken ?? null;
  }, []);

  const logout = useCallback(async (): Promise<void> => {
    const currentSession = session || loadSession();
    const wasAdmin = currentSession?.account.accountType === "SYSTEM_ADMINISTRATOR";
    if (currentSession?.refreshToken) {
      try {
        await logoutApi(currentSession.refreshToken);
      } catch {
        // Clear locally regardless of backend result
      }
    }
    clearSession();
    setSession(null);
    toast.info("Você saiu do sistema.");
    router.push(wasAdmin ? "/admin/login" : "/login");
  }, [session, router]);

  const value: AuthContextValue = {
    account: session?.account ?? null,
    accountType: session?.account.accountType ?? null,
    token: session?.accessToken ?? null,
    isLoading,
    isAuthenticated: Boolean(session?.accessToken),
    loginCompany,
    loginAdmin,
    refreshAuth,
    logout,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return context;
}
