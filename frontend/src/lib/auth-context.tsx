"use client";

import React, { createContext, useContext, useEffect, useState, useCallback } from "react";
import { useRouter } from "next/navigation";
import { toast } from "react-toastify";
import {
  AuthenticatedUser,
  StoredSession,
  loadSession,
  saveSession,
  clearSession,
  loginApi,
  logoutApi,
  extractAuthErrorMessage,
} from "./auth";

interface AuthContextValue {
  user: AuthenticatedUser | null;
  token: string | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  login: (email: string, password: string, redirectTo?: string) => Promise<boolean>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<StoredSession | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const router = useRouter();

  useEffect(() => {
    try {
      const existing = loadSession();
      if (existing) {
        setSession(existing);
      }
    } finally {
      setIsLoading(false);
    }
  }, []);

  const login = useCallback(
    async (email: string, password: string, redirectTo?: string): Promise<boolean> => {
      try {
        const tokenResponse = await loginApi({ email, password });
        const saved = saveSession(tokenResponse);
        setSession(saved);
        toast.success(`Bem-vindo, ${saved.user.fullName}!`);
        if (redirectTo) {
          router.push(redirectTo);
        } else {
          router.push("/");
        }
        return true;
      } catch (err) {
        const message = extractAuthErrorMessage(err);
        toast.error(message);
        return false;
      }
    },
    [router],
  );

  const logout = useCallback(async (): Promise<void> => {
    const currentSession = session || loadSession();
    if (currentSession?.refreshToken) {
      try {
        await logoutApi(currentSession.refreshToken);
      } catch {
        // ignore logout errors, clear locally anyway
      }
    }
    clearSession();
    setSession(null);
    toast.info("Você saiu do sistema.");
    router.push("/login");
  }, [session, router]);

  const value: AuthContextValue = {
    user: session?.user || null,
    token: session?.accessToken || null,
    isLoading,
    isAuthenticated: Boolean(session?.accessToken),
    login,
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
