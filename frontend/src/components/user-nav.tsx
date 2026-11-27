"use client";

import { useAuth } from "@/lib/auth-context";

export function UserNav() {
  const { user, isAuthenticated, logout } = useAuth();

  if (!isAuthenticated || !user) {
    return (
      <a
        href="/login"
        className="rounded-md bg-zinc-900 px-3.5 py-1.5 text-sm font-medium text-white transition-colors hover:bg-zinc-800"
      >
        Entrar
      </a>
    );
  }

  return (
    <div className="flex items-center gap-4">
      <div className="text-right text-xs">
        <p className="font-semibold text-zinc-900">{user.fullName}</p>
        <p className="text-zinc-500">{user.email}</p>
      </div>
      <button
        type="button"
        onClick={() => logout()}
        className="rounded-md border border-zinc-300 px-3 py-1.5 text-xs font-medium text-zinc-700 transition-colors hover:bg-zinc-100"
      >
        Sair
      </button>
    </div>
  );
}
