"use client";

import React, { useState } from "react";
import { KeyRound } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { CompanyProfilePanel } from "@/components/company/CompanyProfilePanel";
import { UpdateOwnCredentialsModal } from "@/components/auth/UpdateOwnCredentialsModal";
import { useLocale } from "@/lib/i18n";

export default function CompanyProfilePage() {
  const { t } = useLocale();
  const [ownCredentialsOpen, setOwnCredentialsOpen] = useState(false);

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.settings.profilePageTitle}
        subtitle={t.settings.profilePageSubtitle}
        actions={
          <button
            type="button"
            onClick={() => setOwnCredentialsOpen(true)}
            className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-3.5 py-2 text-sm font-semibold text-indigo-700 shadow-xs hover:bg-indigo-100"
          >
            <KeyRound className="h-4 w-4" />
            <span>{t.auth.myCredentialsAction}</span>
          </button>
        }
      />
      <CompanyProfilePanel mode="full" />
      <UpdateOwnCredentialsModal
        open={ownCredentialsOpen}
        onClose={() => setOwnCredentialsOpen(false)}
      />
    </AppShell>
  );
}
