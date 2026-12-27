"use client";

import React, { useCallback, useEffect, useState, useSyncExternalStore } from "react";
import { AlertTriangle, ChevronDown, ChevronUp, Power, RefreshCw, WifiOff } from "lucide-react";
import { setBackendUnavailableListener } from "@/lib/api-client";
import {
  getDesktopBackendStatus,
  isTauriRuntime,
  quitDesktopApp,
  retryDesktopBackend,
  setDesktopRuntimeConfig,
  type DesktopBackendStatus,
} from "@/lib/desktop-runtime";
import { useLocale } from "@/lib/i18n";

const emptySubscribe = () => () => {};

function subscribeOnlineStatus(onStoreChange: () => void): () => void {
  if (typeof window === "undefined") {
    return () => {};
  }
  window.addEventListener("online", onStoreChange);
  window.addEventListener("offline", onStoreChange);
  return () => {
    window.removeEventListener("online", onStoreChange);
    window.removeEventListener("offline", onStoreChange);
  };
}

function getOfflineSnapshot(): boolean {
  return typeof navigator !== "undefined" ? !navigator.onLine : false;
}

function getOfflineServerSnapshot(): boolean {
  return false;
}

export function DesktopRuntimeGate({ children }: { children: React.ReactNode }) {
  const { t } = useLocale();
  const mounted = useSyncExternalStore(
    emptySubscribe,
    () => true,
    () => false
  );
  const isDesktop = mounted && isTauriRuntime();
  const isOffline = useSyncExternalStore(
    subscribeOnlineStatus,
    getOfflineSnapshot,
    getOfflineServerSnapshot
  );
  const [status, setStatus] = useState<DesktopBackendStatus | null>(null);
  const [showDiagnostics, setShowDiagnostics] = useState(false);
  const [retrying, setRetrying] = useState(false);
  const [backendUnavailable, setBackendUnavailable] = useState(false);

  const pollStatus = useCallback(async () => {
    try {
      const next = await getDesktopBackendStatus();
      setStatus(next);
      if (next.status === "ready" && next.apiBaseUrl) {
        setDesktopRuntimeConfig(next.apiBaseUrl, next.apiToken);
        setBackendUnavailable(false);
      }
      return next;
    } catch (err) {
      const fallback: DesktopBackendStatus = {
        status: "error",
        apiBaseUrl: null,
        apiToken: null,
        errorMessage: err instanceof Error ? err.message : t.desktop.startupErrorFallback,
        diagnostics: null,
        dataDir: "",
        version: "",
      };
      setStatus(fallback);
      return fallback;
    }
  }, [t.desktop.startupErrorFallback]);

  useEffect(() => {
    setBackendUnavailableListener((unavailable) => setBackendUnavailable(unavailable));

    return () => {
      setBackendUnavailableListener(null);
    };
  }, []);

  useEffect(() => {
    if (!mounted || !isDesktop) return;

    let active = true;
    let timer: ReturnType<typeof setTimeout> | null = null;

    const tick = async () => {
      const current = await pollStatus();
      if (!active) return;
      if (current.status === "starting") {
        timer = setTimeout(tick, 350);
      }
    };

    void tick();
    return () => {
      active = false;
      if (timer) clearTimeout(timer);
    };
  }, [mounted, isDesktop, pollStatus]);

  const handleRetry = async () => {
    setRetrying(true);
    try {
      if (isDesktop) {
        await retryDesktopBackend();
        const next = await pollStatus();
        if (next.status === "starting") {
          const pollUntilDone = async () => {
            const res = await pollStatus();
            if (res.status === "starting") {
              setTimeout(pollUntilDone, 350);
            }
          };
          setTimeout(pollUntilDone, 350);
        }
      } else {
        setBackendUnavailable(false);
        window.location.reload();
      }
    } finally {
      setRetrying(false);
    }
  };

  if (!mounted) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-slate-50">
        <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
      </div>
    );
  }

  if (isDesktop && status?.status !== "ready") {
    if (status?.status === "already_running") {
      return (
        <div className="flex min-h-dvh items-center justify-center bg-slate-50 p-6">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-7 text-center shadow-sm">
            <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-2xl bg-amber-100 text-amber-700">
              <AlertTriangle className="h-6 w-6" />
            </div>
            <h1 className="text-lg font-bold text-slate-900">{t.desktop.alreadyRunningTitle}</h1>
            <p className="mt-2 text-sm text-slate-600">{t.desktop.alreadyRunningSubtitle}</p>
            <button
              type="button"
              onClick={() => void quitDesktopApp()}
              className="mt-6 inline-flex items-center gap-2 rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white hover:bg-slate-800"
            >
              <Power className="h-4 w-4" />
              <span>{t.desktop.closeApp}</span>
            </button>
          </div>
        </div>
      );
    }

    if (status?.status === "error") {
      return (
        <div className="flex min-h-dvh items-center justify-center bg-slate-50 p-6">
          <div className="w-full max-w-xl rounded-2xl border border-rose-200 bg-white p-7 shadow-sm">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-rose-100 text-rose-700">
                <AlertTriangle className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <h1 className="text-lg font-bold text-slate-900">{t.desktop.startupErrorTitle}</h1>
                <p className="mt-1 text-sm text-slate-600">
                  {status.errorMessage || t.desktop.startupErrorFallback}
                </p>
              </div>
            </div>

            <div className="mt-5 flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                disabled={retrying}
                onClick={() => void handleRetry()}
                className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                <RefreshCw className={`h-4 w-4 ${retrying ? "animate-spin" : ""}`} />
                <span>{t.desktop.retryStart}</span>
              </button>

              {status.diagnostics && (
                <button
                  type="button"
                  onClick={() => setShowDiagnostics((prev) => !prev)}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  {showDiagnostics ? (
                    <ChevronUp className="h-4 w-4" />
                  ) : (
                    <ChevronDown className="h-4 w-4" />
                  )}
                  <span>
                    {showDiagnostics ? t.desktop.hideDiagnostics : t.desktop.showDiagnostics}
                  </span>
                </button>
              )}

              <button
                type="button"
                onClick={() => void quitDesktopApp()}
                className="ml-auto inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3.5 py-2 text-sm font-medium text-slate-600 hover:bg-slate-50"
              >
                <Power className="h-4 w-4" />
                <span>{t.desktop.closeApp}</span>
              </button>
            </div>

            {showDiagnostics && status.diagnostics && (
              <pre className="mt-4 max-h-60 overflow-auto rounded-xl bg-slate-900 p-3.5 text-xs leading-relaxed text-slate-100">
                {status.diagnostics}
              </pre>
            )}
          </div>
        </div>
      );
    }

    return (
      <div className="flex min-h-dvh items-center justify-center bg-slate-50 p-6">
        <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
          <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-2xl bg-indigo-600 text-sm font-bold text-white shadow-sm">
            FC
          </div>
          <h1 className="text-lg font-bold text-slate-900">{t.desktop.startingTitle}</h1>
          <p className="mt-1.5 text-sm text-slate-500">{t.desktop.startingSubtitle}</p>
          <div className="mt-6 flex justify-center">
            <div className="h-8 w-8 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
          </div>
        </div>
      </div>
    );
  }

  return (
    <>
      {backendUnavailable && (
        <div className="no-print border-b border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-800">
          <div className="mx-auto flex max-w-[1440px] flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <AlertTriangle className="h-4 w-4 shrink-0 text-rose-600" />
              <span className="font-semibold">{t.desktop.backendUnavailableTitle}:</span>
              <span>{t.desktop.backendUnavailableSubtitle}</span>
            </div>
            <button
              type="button"
              onClick={() => void handleRetry()}
              className="inline-flex items-center gap-1 rounded-lg bg-rose-600 px-2.5 py-1 font-semibold text-white hover:bg-rose-700"
            >
              <RefreshCw className={`h-3 w-3 ${retrying ? "animate-spin" : ""}`} />
              <span>{t.desktop.reconnect}</span>
            </button>
          </div>
        </div>
      )}
      {isDesktop && isOffline && (
        <div className="no-print border-b border-amber-200 bg-amber-50 px-4 py-1.5 text-xs text-amber-800">
          <div className="mx-auto flex max-w-[1440px] items-center gap-2">
            <WifiOff className="h-3.5 w-3.5 shrink-0 text-amber-600" />
            <span>{t.desktop.offlineBanner}</span>
          </div>
        </div>
      )}
      {children}
    </>
  );
}
