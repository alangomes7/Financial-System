"use client";

import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useRouter } from "next/navigation";
import { authApi, companyApi } from "./api";
import {
  authTokenToStoredSession,
  getStoredSession,
  saveStoredSession,
  setUnauthorizedListener,
  type StoredSession,
} from "./api-client";
import type { AuthTokenResponse, CompanyResponse, LoginRequest } from "@/types/api";

interface AuthContextValue {
  session: StoredSession | null;
  company: CompanyResponse | null;
  isLoading: boolean;
  login: (credentials: LoginRequest) => Promise<void>;
  adoptSession: (res: AuthTokenResponse) => Promise<void>;
  logout: () => void;
  refreshCompanyProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const [session, setSession] = useState<StoredSession | null>(null);
  const [company, setCompany] = useState<CompanyResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const logout = useCallback(() => {
    saveStoredSession(null);
    setSession(null);
    setCompany(null);
    router.replace("/login");
  }, [router]);

  useEffect(() => {
    setUnauthorizedListener(() => {
      setSession(null);
      setCompany(null);
      router.replace("/login?expired=1");
    });
    return () => setUnauthorizedListener(null);
  }, [router]);

  const loadCompanyProfile = useCallback(async () => {
    try {
      const profile = await companyApi.me();
      setCompany(profile);
    } catch {
      setCompany(null);
    }
  }, []);

  useEffect(() => {
    let active = true;

    async function bootstrap() {
      const stored = getStoredSession();
      if (!stored) {
        if (active) {
          setIsLoading(false);
        }
        return;
      }

      try {
        const me = await authApi.me();
        if (!active) return;
        const latest = getStoredSession() || stored;
        const verified: StoredSession = {
          ...latest,
          accountId: me.accountId,
          accountType: me.accountType,
          companyId: me.companyId,
          email: me.email,
        };
        saveStoredSession(verified);
        setSession(verified);
        if (verified.accountType === "COMPANY_ACCOUNT") {
          await loadCompanyProfile();
        }
      } catch {
        if (!active) return;
        saveStoredSession(null);
        setSession(null);
        setCompany(null);
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    void bootstrap();
    return () => {
      active = false;
    };
  }, [loadCompanyProfile]);

  const adoptSession = useCallback(
    async (res: AuthTokenResponse) => {
      const next = authTokenToStoredSession(res);
      saveStoredSession(next);
      setSession(next);
      if (next.accountType === "SYSTEM_ADMIN") {
        setCompany(null);
        router.replace("/admin/companies");
      } else {
        await loadCompanyProfile();
        router.replace("/dashboard");
      }
    },
    [loadCompanyProfile, router]
  );

  const login = useCallback(
    async (credentials: LoginRequest) => {
      const res = await authApi.login(credentials);
      await adoptSession(res);
    },
    [adoptSession]
  );

  const refreshCompanyProfile = useCallback(async () => {
    if (session?.accountType === "COMPANY_ACCOUNT") {
      await loadCompanyProfile();
    }
  }, [loadCompanyProfile, session?.accountType]);

  const value = useMemo(
    () => ({
      session,
      company,
      isLoading,
      login,
      adoptSession,
      logout,
      refreshCompanyProfile,
    }),
    [session, company, isLoading, login, adoptSession, logout, refreshCompanyProfile]
  );

  return (
    <AuthContext.Provider value={value}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return ctx;
}
