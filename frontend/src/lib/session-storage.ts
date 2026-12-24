import type { AccountType, AuthTokenResponse } from "@/types/api";

export const AUTH_STORAGE_KEY = "financial_auth_session";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  accountType: AccountType;
  accountId: string;
  companyId: string | null;
  email: string;
}

export interface SessionStorageDriver {
  isDesktop: () => boolean;
  loadDesktopSession: () => Promise<string | null>;
  saveDesktopSession: (sessionJson: string | null) => Promise<void>;
  clearDesktopSession: () => Promise<void>;
}

interface TauriWindowLike extends Window {
  __TAURI__?: {
    core?: {
      invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
    };
  };
  __TAURI_INTERNALS__?: {
    invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
  };
}

function getInvokeFn():
  | (<T>(cmd: string, args?: Record<string, unknown>) => Promise<T>)
  | null {
  if (typeof window === "undefined") return null;
  const w = window as TauriWindowLike;
  return w.__TAURI__?.core?.invoke ?? w.__TAURI_INTERNALS__?.invoke ?? null;
}

const defaultDriver: SessionStorageDriver = {
  isDesktop: () => Boolean(getInvokeFn()),
  loadDesktopSession: async () => {
    const invoke = getInvokeFn();
    if (!invoke) return null;
    return invoke<string | null>("load_secure_auth_session");
  },
  saveDesktopSession: async (sessionJson) => {
    const invoke = getInvokeFn();
    if (!invoke) return;
    await invoke<void>("save_secure_auth_session", {
      sessionJson: sessionJson ?? null,
    });
  },
  clearDesktopSession: async () => {
    const invoke = getInvokeFn();
    if (!invoke) return;
    await invoke<void>("clear_secure_auth_session");
  },
};

let memorySession: StoredSession | null = null;
let sessionHydrated = false;

export function parseStoredSessionJson(
  raw: string | null | undefined
): StoredSession | null {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (!parsed.accessToken || !parsed.refreshToken || !parsed.accountType) {
      return null;
    }
    return {
      accessToken: parsed.accessToken,
      refreshToken: parsed.refreshToken,
      accountType: parsed.accountType,
      accountId: parsed.accountId || "",
      companyId: parsed.companyId ?? null,
      email: parsed.email || "",
    };
  } catch {
    return null;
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

function clearLegacyLocalStorageSession(): void {
  if (typeof window === "undefined" || typeof localStorage === "undefined") {
    return;
  }
  try {
    localStorage.removeItem(AUTH_STORAGE_KEY);
  } catch {
    // ignore storage access errors
  }
}

export async function hydrateStoredSession(
  driver: SessionStorageDriver = defaultDriver
): Promise<StoredSession | null> {
  if (typeof window === "undefined") return null;

  if (driver.isDesktop()) {
    try {
      const vaultRaw = await driver.loadDesktopSession();
      const vaultSession = parseStoredSessionJson(vaultRaw);
      if (vaultSession) {
        memorySession = vaultSession;
        sessionHydrated = true;
        clearLegacyLocalStorageSession();
        return vaultSession;
      }

      // Seamless one-time migration if a legacy build left tokens in localStorage
      const legacyRaw =
        typeof localStorage !== "undefined"
          ? localStorage.getItem(AUTH_STORAGE_KEY)
          : null;
      const legacySession = parseStoredSessionJson(legacyRaw);
      clearLegacyLocalStorageSession();

      if (legacySession) {
        memorySession = legacySession;
        sessionHydrated = true;
        await driver
          .saveDesktopSession(JSON.stringify(legacySession))
          .catch(() => {});
        return legacySession;
      }
    } catch {
      // If secure vault cannot be read, safely require login
    }

    memorySession = null;
    sessionHydrated = true;
    return null;
  }

  try {
    const raw =
      typeof localStorage !== "undefined"
        ? localStorage.getItem(AUTH_STORAGE_KEY)
        : null;
    memorySession = parseStoredSessionJson(raw);
  } catch {
    memorySession = null;
  }
  sessionHydrated = true;
  return memorySession;
}

export function getStoredSession(
  driver: SessionStorageDriver = defaultDriver
): StoredSession | null {
  if (typeof window === "undefined") return null;
  if (driver.isDesktop()) {
    return memorySession;
  }
  if (sessionHydrated && memorySession) {
    return memorySession;
  }
  try {
    const raw =
      typeof localStorage !== "undefined"
        ? localStorage.getItem(AUTH_STORAGE_KEY)
        : null;
    const parsed = parseStoredSessionJson(raw);
    memorySession = parsed;
    return parsed;
  } catch {
    return null;
  }
}

export function saveStoredSession(
  session: StoredSession | null,
  driver: SessionStorageDriver = defaultDriver
): void {
  memorySession = session;
  sessionHydrated = true;

  if (typeof window === "undefined") return;

  if (driver.isDesktop()) {
    clearLegacyLocalStorageSession();
    if (!session) {
      void driver.clearDesktopSession().catch(() => {});
    } else {
      void driver.saveDesktopSession(JSON.stringify(session)).catch(() => {});
    }
    return;
  }

  try {
    if (typeof localStorage !== "undefined") {
      if (!session) {
        localStorage.removeItem(AUTH_STORAGE_KEY);
      } else {
        localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
      }
    }
  } catch {
    // ignore storage quota errors
  }
}
