"use client";

import React, { useEffect } from "react";
import { useRouter } from "next/navigation";
import { AccountType } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";

interface ProtectedRouteProps {
  children: React.ReactNode;
  requiredAccountType?: AccountType;
}

export function ProtectedRoute({
  children,
  requiredAccountType = "COMPANY",
}: ProtectedRouteProps) {
  const { isAuthenticated, isLoading, accountType } = useAuth();
  const router = useRouter();

  const isAuthorized = Boolean(
    isAuthenticated && accountType && accountType === requiredAccountType,
  );

  useEffect(() => {
    if (isLoading) return;

    if (!isAuthenticated) {
      router.replace(requiredAccountType === "SYSTEM_ADMINISTRATOR" ? "/admin/login" : "/login");
      return;
    }

    if (accountType !== requiredAccountType) {
      router.replace(accountType === "SYSTEM_ADMINISTRATOR" ? "/admin/companies" : "/");
    }
  }, [isAuthenticated, isLoading, accountType, requiredAccountType, router]);

  if (isLoading || !isAuthorized) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center p-8 text-center">
        <div
          className="h-8 w-8 animate-spin rounded-full border-4 border-zinc-300 border-t-zinc-900"
          role="status"
          aria-label="Verificando autenticação"
        />
        <p className="mt-4 text-sm text-zinc-500">Verificando sessão...</p>
      </div>
    );
  }

  return <>{children}</>;
}
