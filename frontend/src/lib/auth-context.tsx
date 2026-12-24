"use client";

import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useRouter } from "next/navigation";
import { authApi, companyApi, settingsApi } from "./api";
import {
  ApiError,
  authTokenToStoredSession,
  getStoredSession,
  hydrateStoredSession,
  saveStoredSession,
  setUnauthorizedListener,
  type StoredSession,
} from "./api-client";
import {
  EVENT_DESKTOP_LOGOUT_REQUESTED,
  isTauriRuntime,
  listenDesktopEvent,
} from "./desktop-runtime";
import type {
  AuthTokenResponse,
  CompanyResponse,
  CompanySettingsResponse,
  LoginRequest,
} from "@/types/api";

interface AuthContextValue {
  session: StoredSession | null;
  company: CompanyResponse | null;
  companySettings: CompanySettingsResponse | null;
  companyLogoUrl: string | null;
  isLoading: boolean;
  login: (credentials: LoginRequest) => Promise<void>;
  adoptSession: (res: AuthTokenResponse) => Promise<void>;
  logout: () => void;
  updateSessionEmail: (nextEmail: string) => void;
  setCompanyProfile: (next: CompanyResponse) => void;
  refreshCompanyProfile: () => Promise<void>;
  refreshCompanyBranding: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const [session, setSession] = useState<StoredSession | null>(null);
  const [company, setCompany] = useState<CompanyResponse | null>(null);
  const [companySettings, setCompanySettings] = useState<CompanySettingsResponse | null>(null);
  const [companyLogoUrl, setCompanyLogoUrl] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const logoUrlRef = useRef<string | null>(null);

  const replaceLogoUrl = useCallback((nextUrl: string | null) => {
    const prev = logoUrlRef.current;
    if (prev && prev !== nextUrl) {
      URL.revokeObjectURL(prev);
    }
    logoUrlRef.current = nextUrl;
    setCompanyLogoUrl(nextUrl);
  }, []);

  useEffect(() => {
    return () => {
      if (logoUrlRef.current) {
        URL.revokeObjectURL(logoUrlRef.current);
        logoUrlRef.current = null;
      }
    };
  }, []);

  const clearCompanyState = useCallback(() => {
    setCompany(null);
    setCompanySettings(null);
    replaceLogoUrl(null);
  }, [replaceLogoUrl]);

  const logout = useCallback(() => {
    const existing = getStoredSession();
    saveStoredSession(null);
    setSession(null);
    clearCompanyState();
    if (existing) {
      const revokeFn =
        existing.accountType === "SYSTEM_ADMIN"
          ? authApi.logoutAdmin
          : authApi.logoutCompany;
      void revokeFn(existing.refreshToken, existing.accessToken).catch(() => {
        // local credentials are cleared regardless of network/backend state
      });
    }
    router.replace("/login");
  }, [clearCompanyState, router]);

  useEffect(() => {
    if (!isTauriRuntime()) return;
    let unlisten: (() => void) | null = null;
    let cancelled = false;

    void listenDesktopEvent(EVENT_DESKTOP_LOGOUT_REQUESTED, () => {
      if (!cancelled) {
        logout();
      }
    }).then((fn) => {
      if (cancelled) {
        fn();
      } else {
        unlisten = fn;
      }
    });

    return () => {
      cancelled = true;
      if (unlisten) {
        unlisten();
      }
    };
  }, [logout]);

  useEffect(() => {
    setUnauthorizedListener(() => {
      setSession(null);
      clearCompanyState();
      router.replace("/login?expired=1");
    });
    return () => setUnauthorizedListener(null);
  }, [clearCompanyState, router]);

  const loadLogoForSettings = useCallback(
    async (settings: CompanySettingsResponse | null) => {
      if (!settings?.hasLogo) {
        replaceLogoUrl(null);
        return;
      }
      try {
        const { blob } = await companyApi.fetchLogoBlob();
        replaceLogoUrl(URL.createObjectURL(blob));
      } catch {
        replaceLogoUrl(null);
      }
    },
    [replaceLogoUrl]
  );

  const loadCompanyProfile = useCallback(async () => {
    const [profileRes, settingsRes] = await Promise.allSettled([
      companyApi.me(),
      settingsApi.get(),
    ]);

    if (profileRes.status === "fulfilled") {
      setCompany(profileRes.value);
    } else {
      setCompany(null);
    }

    if (settingsRes.status === "fulfilled") {
      setCompanySettings(settingsRes.value);
      await loadLogoForSettings(settingsRes.value);
    } else {
      setCompanySettings(null);
      replaceLogoUrl(null);
    }
  }, [loadLogoForSettings, replaceLogoUrl]);

  useEffect(() => {
    let active = true;

    async function bootstrap() {
      const stored = await hydrateStoredSession();
      if (!active) return;
      if (!stored) {
        setIsLoading(false);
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
      } catch (err) {
        if (!active) return;
        if (err instanceof ApiError && err.status === 0) {
          // Transient backend unavailability: preserve stored credentials so session isn't destroyed
          setSession(stored);
        } else {
          saveStoredSession(null);
          setSession(null);
          clearCompanyState();
        }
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
  }, [clearCompanyState, loadCompanyProfile]);

  const adoptSession = useCallback(
    async (res: AuthTokenResponse) => {
      const next = authTokenToStoredSession(res);
      saveStoredSession(next);
      setSession(next);
      if (next.accountType === "SYSTEM_ADMIN") {
        clearCompanyState();
        router.replace("/admin/companies");
      } else {
        await loadCompanyProfile();
        router.replace("/dashboard");
      }
    },
    [clearCompanyState, loadCompanyProfile, router]
  );

  const login = useCallback(
    async (credentials: LoginRequest) => {
      const res = await authApi.login(credentials);
      await adoptSession(res);
    },
    [adoptSession]
  );

  const setCompanyProfile = useCallback((next: CompanyResponse) => {
    setCompany(next);
  }, []);

  const updateSessionEmail = useCallback((nextEmail: string) => {
    const trimmed = nextEmail.trim().toLowerCase();
    if (!trimmed) return;
    setSession((prev) => {
      if (!prev) return prev;
      const updated: StoredSession = { ...prev, email: trimmed };
      saveStoredSession(updated);
      return updated;
    });
    setCompany((prev) => (prev ? { ...prev, accountEmail: trimmed } : prev));
  }, []);

  const refreshCompanyProfile = useCallback(async () => {
    if (session?.accountType === "COMPANY_ACCOUNT") {
      await loadCompanyProfile();
    }
  }, [loadCompanyProfile, session?.accountType]);

  const refreshCompanyBranding = useCallback(async () => {
    if (session?.accountType !== "COMPANY_ACCOUNT") {
      return;
    }
    try {
      const nextSettings = await settingsApi.get();
      setCompanySettings(nextSettings);
      await loadLogoForSettings(nextSettings);
    } catch {
      // keep existing branding state on transient errors
    }
  }, [loadLogoForSettings, session?.accountType]);

  const value = useMemo(
    () => ({
      session,
      company,
      companySettings,
      companyLogoUrl,
      isLoading,
      login,
      adoptSession,
      logout,
      updateSessionEmail,
      setCompanyProfile,
      refreshCompanyProfile,
      refreshCompanyBranding,
    }),
    [
      session,
      company,
      companySettings,
      companyLogoUrl,
      isLoading,
      login,
      adoptSession,
      logout,
      updateSessionEmail,
      setCompanyProfile,
      refreshCompanyProfile,
      refreshCompanyBranding,
    ]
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
