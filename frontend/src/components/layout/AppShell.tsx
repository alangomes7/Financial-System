"use client";

import React, { Suspense, useEffect, useState, useSyncExternalStore } from "react";
import { useRouter } from "next/navigation";
import { useAuth } from "@/lib/auth-context";
import { getNavItemsForRole } from "@/lib/navigation";
import type { AccountType } from "@/types/api";
import { SidebarDrawer } from "./SidebarDrawer";
import { TopBar } from "./TopBar";

const SIDEBAR_COLLAPSED_KEY = "financial_sidebar_collapsed";
const sidebarListeners = new Set<() => void>();
let fallbackCollapsed = false;

function subscribeSidebarCollapsed(onStoreChange: () => void): () => void {
  sidebarListeners.add(onStoreChange);
  const handleStorage = (event: StorageEvent) => {
    if (event.key === SIDEBAR_COLLAPSED_KEY || event.key === null) {
      onStoreChange();
    }
  };
  if (typeof window !== "undefined") {
    window.addEventListener("storage", handleStorage);
  }
  return () => {
    sidebarListeners.delete(onStoreChange);
    if (typeof window !== "undefined") {
      window.removeEventListener("storage", handleStorage);
    }
  };
}

function getSidebarCollapsedSnapshot(): boolean {
  try {
    const saved = localStorage.getItem(SIDEBAR_COLLAPSED_KEY);
    if (saved === "true") return true;
    if (saved === "false") return false;
  } catch {
    return fallbackCollapsed;
  }
  return fallbackCollapsed;
}

function getSidebarCollapsedServerSnapshot(): boolean {
  return false;
}

interface AppShellProps {
  children: React.ReactNode;
  requiredRole?: AccountType;
}

function AppShellInner({ children, requiredRole }: AppShellProps) {
  const router = useRouter();
  const { session, isLoading } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const collapsed = useSyncExternalStore(
    subscribeSidebarCollapsed,
    getSidebarCollapsedSnapshot,
    getSidebarCollapsedServerSnapshot
  );

  const toggleCollapse = () => {
    const next = !collapsed;
    fallbackCollapsed = next;
    try {
      localStorage.setItem(SIDEBAR_COLLAPSED_KEY, String(next));
    } catch {
      // ignore
    }
    sidebarListeners.forEach((listener) => listener());
  };

  useEffect(() => {
    if (isLoading) return;
    if (!session) {
      router.replace("/login");
      return;
    }
    if (requiredRole && session.accountType !== requiredRole) {
      router.replace(
        session.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard"
      );
    }
  }, [isLoading, requiredRole, router, session]);

  if (isLoading || !session || (requiredRole && session.accountType !== requiredRole)) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-slate-50">
        <div className="flex flex-col items-center gap-3">
          <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
          <p className="text-sm font-medium text-slate-500">Loading workspace...</p>
        </div>
      </div>
    );
  }

  const navItems = getNavItemsForRole(session.accountType);

  return (
    <div className="flex min-h-dvh bg-slate-50 text-slate-900">
      <div className="no-print">
        <SidebarDrawer
          items={navItems}
          mobileOpen={mobileOpen}
          onCloseMobile={() => setMobileOpen(false)}
          collapsed={collapsed}
          onToggleCollapse={toggleCollapse}
        />
      </div>
      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar
          items={navItems}
          onOpenMobileDrawer={() => setMobileOpen(true)}
        />
        <main className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-6 sm:px-6 lg:px-8">
          {children}
        </main>
      </div>
    </div>
  );
}

export function AppShell({ children, requiredRole }: AppShellProps) {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-dvh items-center justify-center bg-slate-50">
          <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
        </div>
      }
    >
      <AppShellInner requiredRole={requiredRole}>{children}</AppShellInner>
    </Suspense>
  );
}
