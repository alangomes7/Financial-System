"use client";

import React, { createContext, useCallback, useContext, useMemo, useSyncExternalStore } from "react";
import type { AppLocale } from "./format";
import { en, type Translations } from "./translations/en";
import { ptBR } from "./translations/pt-BR";

const LOCALE_STORAGE_KEY = "financial_locale";
const localeListeners = new Set<() => void>();
let fallbackLocale: AppLocale = "en";

function subscribeLocale(onStoreChange: () => void): () => void {
  localeListeners.add(onStoreChange);
  const handleStorage = (event: StorageEvent) => {
    if (event.key === LOCALE_STORAGE_KEY || event.key === null) {
      onStoreChange();
    }
  };
  if (typeof window !== "undefined") {
    window.addEventListener("storage", handleStorage);
  }
  return () => {
    localeListeners.delete(onStoreChange);
    if (typeof window !== "undefined") {
      window.removeEventListener("storage", handleStorage);
    }
  };
}

function getLocaleSnapshot(): AppLocale {
  try {
    const saved = localStorage.getItem(LOCALE_STORAGE_KEY);
    if (saved === "en" || saved === "pt-BR") {
      return saved;
    }
  } catch {
    return fallbackLocale;
  }
  return fallbackLocale;
}

function getLocaleServerSnapshot(): AppLocale {
  return "en";
}

interface LocaleContextValue {
  locale: AppLocale;
  setLocale: (locale: AppLocale) => void;
  t: Translations;
}

const LocaleContext = createContext<LocaleContextValue | undefined>(undefined);

export function LocaleProvider({ children }: { children: React.ReactNode }) {
  const locale = useSyncExternalStore(
    subscribeLocale,
    getLocaleSnapshot,
    getLocaleServerSnapshot
  );

  const setLocale = useCallback((next: AppLocale) => {
    fallbackLocale = next;
    try {
      localStorage.setItem(LOCALE_STORAGE_KEY, next);
    } catch {
      // ignore storage errors
    }
    localeListeners.forEach((listener) => listener());
  }, []);

  const t = locale === "pt-BR" ? ptBR : en;

  const value = useMemo(() => ({ locale, setLocale, t }), [locale, setLocale, t]);

  return (
    <LocaleContext.Provider value={value}>
      {children}
    </LocaleContext.Provider>
  );
}

export function useLocale(): LocaleContextValue {
  const ctx = useContext(LocaleContext);
  if (!ctx) {
    throw new Error("useLocale must be used within a LocaleProvider");
  }
  return ctx;
}
