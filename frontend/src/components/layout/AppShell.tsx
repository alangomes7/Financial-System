"use client";

import React, { Suspense, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { useAuth } from "@/lib/auth-context";
import { getNavItemsForRole } from "@/lib/navigation";
import type { AccountType } from "@/types/api";
import { UpdateOwnCredentialsModal } from "@/components/auth/UpdateOwnCredentialsModal";
import { SidebarDrawer } from "./SidebarDrawer";
import { TopBar } from "./TopBar";

const SIDEBAR_COLLAPSED_KEY = "financial_sidebar_collapsed";

interface AppShellProps {
  children: React.ReactNode;
  requiredRole?: AccountType;
}

function AppShellInner({ children, requiredRole }: AppShellProps) {
  const router = useRouter();
  const { session, isLoading } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [ownCredentialsOpen, setOwnCredentialsOpen] = useState(false);

  useEffect(() => {
    try {
      const saved = localStorage.getItem(SIDEBAR_COLLAPSED_KEY);
      if (saved === "true") setCollapsed(true);
    } catch {
      // ignore
    }
  }, []);

  const toggleCollapse = () => {
    setCollapsed((prev) => {
      const next = !prev;
      try {
        localStorage.setItem(SIDEBAR_COLLAPSED_KEY, String(next));
      } catch {
        // ignore
      }
      return next;
    });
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
          onOpenCredentials={() => setOwnCredentialsOpen(true)}
        />
      </div>
      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar
          items={navItems}
          onOpenMobileDrawer={() => setMobileOpen(true)}
          onOpenCredentials={() => setOwnCredentialsOpen(true)}
        />
        <main className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-6 sm:px-6 lg:px-8">
          {children}
        </main>
      </div>
      <UpdateOwnCredentialsModal
        open={ownCredentialsOpen}
        onClose={() => setOwnCredentialsOpen(false)}
      />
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
