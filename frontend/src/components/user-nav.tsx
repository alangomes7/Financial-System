"use client";

import React from "react";
import { useAuth } from "@/lib/auth-context";

export function UserNav() {
  const { account, accountType, isAuthenticated, logout } = useAuth();

  if (!isAuthenticated || !account) {
    return null;
  }

  const badgeLabel =
    accountType === "SYSTEM_ADMINISTRATOR" ? "Administrador do Sistema" : "Empresa";

  return (
    <div className="flex items-center gap-3 text-sm">
      <div className="hidden md:flex flex-col text-right leading-tight">
        <span className="font-medium text-zinc-900">{account.displayName}</span>
        <span className="text-xs text-zinc-500">{account.email}</span>
      </div>
      <span className="hidden sm:inline-flex items-center rounded-full bg-zinc-100 px-2.5 py-0.5 text-xs font-medium text-zinc-700 border border-zinc-200">
        {badgeLabel}
      </span>
      <button
        type="button"
        onClick={logout}
        className="rounded-md bg-white px-3 py-1.5 text-xs font-medium text-zinc-700 border border-zinc-300 shadow-sm hover:bg-zinc-50 focus:outline-none focus:ring-2 focus:ring-zinc-900 focus:ring-offset-1 transition-colors"
      >
        Sair
      </button>
    </div>
  );
}
