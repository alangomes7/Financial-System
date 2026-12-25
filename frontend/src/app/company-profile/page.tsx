"use client";

import React from "react";
import Link from "next/link";
import { KeyRound } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { CompanyProfilePanel } from "@/components/company/CompanyProfilePanel";
import { useLocale } from "@/lib/i18n";

export default function CompanyProfilePage() {
  const { t } = useLocale();

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.settings.profilePageTitle}
        subtitle={t.settings.profilePageSubtitle}
        actions={
          <Link
            href="/settings?tab=credentials"
            className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-3.5 py-2 text-sm font-semibold text-indigo-700 shadow-xs hover:bg-indigo-100"
          >
            <KeyRound className="h-4 w-4" />
            <span>{t.auth.myCredentialsAction}</span>
          </Link>
        }
      />
      <CompanyProfilePanel mode="full" />
    </AppShell>
  );
}
