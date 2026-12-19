"use client";

import React from "react";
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
      />
      <CompanyProfilePanel mode="full" />
    </AppShell>
  );
}
