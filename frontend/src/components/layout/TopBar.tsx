"use client";

import React, { useState } from "react";
import Link from "next/link";
import { KeyRound, LogOut, Menu, Power } from "lucide-react";
import type { NavItem } from "@/lib/navigation";
import { useLocale } from "@/lib/i18n";
import { useAuth } from "@/lib/auth-context";
import { isDesktopMode, quitDesktopApp } from "@/lib/desktop-runtime";
import { isValidHexColor } from "@/lib/file-validation";
import { LanguageSwitcher } from "@/components/ui/LanguageSwitcher";
import { UpdateOwnCredentialsModal } from "@/components/auth/UpdateOwnCredentialsModal";
import { TopCascadeMenu } from "./TopCascadeMenu";

interface TopBarProps {
  items: NavItem[];
  onOpenMobileDrawer: () => void;
}

export function TopBar({ items, onOpenMobileDrawer }: TopBarProps) {
  const { t } = useLocale();
  const { session, company, companySettings, companyLogoUrl, logout } = useAuth();
  const [credentialsOpen, setCredentialsOpen] = useState(false);

  const homeHref =
    session?.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard";
  const brandColor =
    session?.accountType === "COMPANY_ACCOUNT" &&
    companySettings?.brandPrimaryColor &&
    isValidHexColor(companySettings.brandPrimaryColor)
      ? companySettings.brandPrimaryColor
      : null;

  return (
    <header className="no-print sticky top-0 z-30 flex h-16 w-full items-center justify-between gap-3 border-b border-slate-200 bg-white/95 px-4 backdrop-blur-xs sm:px-6">
      <div className="flex min-w-0 items-center gap-3">
        {/* Mobile Hamburger */}
        <button
          type="button"
          onClick={onOpenMobileDrawer}
          aria-label={t.common.openMenu}
          className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-slate-200 bg-white text-slate-700 transition hover:bg-slate-50 lg:hidden"
        >
          <Menu className="h-5 w-5" />
        </button>

        {/* Mobile Brand Link */}
        <Link href={homeHref} className="flex items-center gap-2 lg:hidden">
          {session?.accountType === "COMPANY_ACCOUNT" && companyLogoUrl ? (
            /* eslint-disable-next-line @next/next/no-img-element */
            <img
              src={companyLogoUrl}
              alt={company?.name || "Logo"}
              className="h-8 w-8 rounded-lg border border-slate-200 bg-white object-contain p-0.5"
            />
          ) : (
            <div
              className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-xs font-bold text-white"
              style={brandColor ? { backgroundColor: brandColor } : undefined}
            >
              FC
            </div>
          )}
          <span className="truncate text-sm font-bold text-slate-900">
            {company?.name || t.brand.name}
          </span>
        </Link>

        {/* Desktop Top Cascading Dropdown Navigation */}
        <TopCascadeMenu items={items} />
      </div>

      <div className="flex shrink-0 items-center gap-2.5 sm:gap-3">
        <LanguageSwitcher compact />

        {session?.accountType === "SYSTEM_ADMIN" ? (
          <button
            type="button"
            onClick={() => setCredentialsOpen(true)}
            title={t.auth.updateOwnCredentialsTitle}
            className="hidden items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 transition hover:border-indigo-300 hover:bg-indigo-50/50 sm:flex"
          >
            <div className="h-2 w-2 rounded-full bg-emerald-500" />
            <div className="max-w-[170px] text-left">
              <p className="truncate text-xs font-semibold text-slate-800">
                {session.email || t.enums.accountType.SYSTEM_ADMIN}
              </p>
            </div>
            <KeyRound className="h-3.5 w-3.5 shrink-0 text-slate-500" />
          </button>
        ) : (
          <Link
            href="/company-profile"
            title={t.nav.companyProfile}
            className="hidden items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 transition hover:border-indigo-300 hover:bg-indigo-50/50 sm:flex"
          >
            {companyLogoUrl ? (
              /* eslint-disable-next-line @next/next/no-img-element */
              <img
                src={companyLogoUrl}
                alt={company?.name || "Logo"}
                className="h-5 w-5 rounded bg-white object-contain"
              />
            ) : (
              <div
                className="h-2 w-2 rounded-full bg-emerald-500"
                style={brandColor ? { backgroundColor: brandColor } : undefined}
              />
            )}
            <div className="max-w-[170px]">
              <p className="truncate text-xs font-semibold text-slate-800">
                {company?.name || session?.email}
              </p>
            </div>
          </Link>
        )}

        <button
          type="button"
          onClick={() => setCredentialsOpen(true)}
          title={t.auth.myCredentialsAction}
          aria-label={t.auth.myCredentialsAction}
          className="inline-flex h-9 items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-2.5 text-xs font-medium text-slate-600 transition hover:border-indigo-200 hover:bg-indigo-50 hover:text-indigo-700"
        >
          <KeyRound className="h-3.5 w-3.5" />
          <span className="hidden xl:inline">{t.auth.myCredentialsAction}</span>
        </button>

        <button
          type="button"
          onClick={logout}
          title={t.common.signOut}
          aria-label={t.common.signOut}
          className="hidden h-9 items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-2.5 text-xs font-medium text-slate-600 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-700 sm:inline-flex"
        >
          <LogOut className="h-3.5 w-3.5" />
          <span className="hidden xl:inline">{t.common.signOut}</span>
        </button>

        {isDesktopMode() && (
          <button
            type="button"
            onClick={() => void quitDesktopApp()}
            title={t.desktop.exitDesktop}
            aria-label={t.desktop.exitDesktop}
            className="hidden h-9 items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-2.5 text-xs font-medium text-slate-600 transition hover:border-slate-300 hover:bg-slate-100 sm:inline-flex"
          >
            <Power className="h-3.5 w-3.5" />
            <span className="hidden xl:inline">{t.desktop.exitDesktop}</span>
          </button>
        )}
      </div>

      <UpdateOwnCredentialsModal
        open={credentialsOpen}
        onClose={() => setCredentialsOpen(false)}
      />
    </header>
  );
}
