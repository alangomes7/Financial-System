"use client";

import React from "react";
import { useAuth } from "@/lib/auth-context";

function getAccountInitials(displayName: string): string {
  const words = displayName.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) {
    return "U";
  }
  return words
    .slice(0, 2)
    .map((word) => word[0]?.toUpperCase() ?? "")
    .join("") || "U";
}

export function UserNav({ collapsed = false }: { collapsed?: boolean }) {
  const { account, accountType, isAuthenticated } = useAuth();

  if (!isAuthenticated || !account) {
    return null;
  }

  const badgeLabel =
    accountType === "SYSTEM_ADMINISTRATOR" ? "Administrador do Sistema" : "Empresa";
  const initials = getAccountInitials(account.displayName);

  return (
    <div data-testid="sidebar-user-account" className="min-w-0">
      <div className={`flex items-center ${collapsed ? "justify-center" : "gap-3"}`}>
        <div
          aria-hidden="true"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-zinc-900 text-xs font-semibold text-white"
        >
          {initials}
        </div>
        <div className={`min-w-0 flex-1 leading-tight ${collapsed ? "sr-only" : ""}`}>
          <p className="truncate text-sm font-semibold text-zinc-900" title={account.displayName}>
            {account.displayName}
          </p>
          <p className="truncate text-xs text-zinc-500" title={account.email}>
            {account.email}
          </p>
        </div>
      </div>
      <div className={`mt-2.5 ${collapsed ? "sr-only" : ""}`}>
        <span className="inline-flex items-center rounded-full border border-zinc-200 bg-zinc-100 px-2.5 py-0.5 text-xs font-medium text-zinc-700">
          {badgeLabel}
        </span>
      </div>
    </div>
  );
}
