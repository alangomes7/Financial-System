"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { desktopSetupApi } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";
import { isDesktopMode } from "@/lib/desktop-runtime";

export default function HomePage() {
  const router = useRouter();
  const { session, isLoading } = useAuth();

  useEffect(() => {
    if (isLoading) return;
    if (session) {
      router.replace(
        session.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard"
      );
      return;
    }

    if (!isDesktopMode()) {
      router.replace("/login");
      return;
    }

    let active = true;
    desktopSetupApi
      .status()
      .then((res) => {
        if (!active) return;
        router.replace(res.initialized ? "/login" : "/setup");
      })
      .catch(() => {
        if (active) router.replace("/login");
      });

    return () => {
      active = false;
    };
  }, [isLoading, router, session]);

  return (
    <div className="flex min-h-dvh items-center justify-center bg-slate-50">
      <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
    </div>
  );
}
