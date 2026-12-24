"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useSearchParams } from "next/navigation";
import {
  ChevronDown,
  ChevronRight,
  KeyRound,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  X,
} from "lucide-react";
import {
  hasActiveDescendant,
  isHrefActive,
  type NavItem,
} from "@/lib/navigation";
import { useLocale } from "@/lib/i18n";
import { useAuth } from "@/lib/auth-context";
import { formatCompanyPdfIdentificationLine } from "@/lib/format";
import { isValidHexColor } from "@/lib/file-validation";
import { NavIcon } from "./NavIcon";

interface SidebarDrawerProps {
  items: NavItem[];
  mobileOpen: boolean;
  onCloseMobile: () => void;
  collapsed: boolean;
  onToggleCollapse: () => void;
  onOpenCredentials: () => void;
}

export function SidebarDrawer({
  items,
  mobileOpen,
  onCloseMobile,
  collapsed,
  onToggleCollapse,
  onOpenCredentials,
}: SidebarDrawerProps) {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const searchStr = searchParams.toString();
  const { t } = useLocale();
  const { session, company, companySettings, companyLogoUrl, logout } = useAuth();

  const [expandedIds, setExpandedIds] = useState<Record<string, boolean>>({});
  const [flyoutId, setFlyoutId] = useState<string | null>(null);

  // Auto-expand active ancestor groups on route change
  useEffect(() => {
    const next: Record<string, boolean> = {};
    const markActive = (list: NavItem[]) => {
      for (const item of list) {
        if (item.children && hasActiveDescendant(item, pathname, searchStr)) {
          next[item.id] = true;
          markActive(item.children);
        }
      }
    };
    markActive(items);
    setExpandedIds((prev) => ({ ...prev, ...next }));
    setFlyoutId(null);
  }, [items, pathname, searchStr]);

  // Lock body scroll when mobile drawer is open + close on Escape
  useEffect(() => {
    if (!mobileOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onCloseMobile();
    };
    document.addEventListener("keydown", onKeyDown);
    const prev = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKeyDown);
      document.body.style.overflow = prev;
    };
  }, [mobileOpen, onCloseMobile]);

  const toggleGroup = (id: string) => {
    setExpandedIds((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  const renderDrawerItems = (isRail: boolean) => {
    if (isRail) {
      return (
        <div className="flex flex-col items-center gap-1.5 px-2 py-3">
          {items.map((item) => {
            const active = hasActiveDescendant(item, pathname, searchStr);
            const hasChildren = Boolean(item.children && item.children.length > 0);
            const isFlyoutOpen = flyoutId === item.id;

            return (
              <div
                key={item.id}
                className="relative w-full"
                onMouseEnter={() => setFlyoutId(item.id)}
                onMouseLeave={() => setFlyoutId(null)}
              >
                <button
                  type="button"
                  onClick={() => setFlyoutId(isFlyoutOpen ? null : item.id)}
                  title={t.nav[item.labelKey]}
                  className={`flex h-11 w-full items-center justify-center rounded-xl transition ${
                    active || isFlyoutOpen
                      ? "bg-indigo-50 text-indigo-700"
                      : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                  }`}
                >
                  <NavIcon name={item.icon} className="h-5 w-5" />
                </button>

                {hasChildren && isFlyoutOpen && (
                  <div className="animate-dropdown absolute left-full top-0 z-50 ml-2 w-60 rounded-xl border border-slate-200 bg-white p-2 shadow-xl ring-1 ring-slate-900/5">
                    <p className="px-2.5 py-1.5 text-xs font-bold uppercase tracking-wider text-slate-400">
                      {t.nav[item.labelKey]}
                    </p>
                    <div className="mt-1 space-y-1">
                      {item.children!.map((child) => (
                        <div key={child.id}>
                          {child.children && child.children.length > 0 ? (
                            <div className="space-y-0.5 py-1">
                              <Link
                                href={child.href || "#"}
                                onClick={() => setFlyoutId(null)}
                                className="flex items-center gap-2 rounded-lg px-2.5 py-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500 hover:bg-slate-50 hover:text-slate-900"
                              >
                                <NavIcon name={child.icon} className="h-3.5 w-3.5" />
                                <span>{t.nav[child.labelKey]}</span>
                              </Link>
                              {child.children.map((leaf) => {
                                const leafActive = isHrefActive(leaf.href, pathname, searchStr);
                                return (
                                  <Link
                                    key={leaf.id}
                                    href={leaf.href || "#"}
                                    onClick={() => setFlyoutId(null)}
                                    className={`block rounded-lg py-1.5 pl-7 pr-2.5 text-sm transition ${
                                      leafActive
                                        ? "bg-indigo-50 font-semibold text-indigo-700"
                                        : "text-slate-700 hover:bg-slate-100"
                                    }`}
                                  >
                                    {t.nav[leaf.labelKey]}
                                  </Link>
                                );
                              })}
                            </div>
                          ) : (
                            <Link
                              href={child.href || "#"}
                              onClick={() => setFlyoutId(null)}
                              className={`flex items-center gap-2 rounded-lg px-2.5 py-2 text-sm font-medium transition ${
                                isHrefActive(child.href, pathname, searchStr)
                                  ? "bg-indigo-50 text-indigo-700"
                                  : "text-slate-700 hover:bg-slate-100"
                              }`}
                            >
                              <NavIcon name={child.icon} className="h-4 w-4 opacity-80" />
                              <span>{t.nav[child.labelKey]}</span>
                            </Link>
                          )}
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      );
    }

    return (
      <div className="space-y-1 px-3 py-3">
        {items.map((topItem) => {
          const topActive = hasActiveDescendant(topItem, pathname, searchStr);
          const hasChildren = Boolean(topItem.children && topItem.children.length > 0);
          const isExpanded = Boolean(expandedIds[topItem.id]);

          return (
            <div key={topItem.id} className="space-y-0.5">
              {hasChildren ? (
                <button
                  type="button"
                  onClick={() => toggleGroup(topItem.id)}
                  aria-expanded={isExpanded}
                  className={`flex w-full items-center justify-between rounded-xl px-3 py-2.5 text-left text-sm font-semibold transition ${
                    topActive
                      ? "bg-indigo-50/90 text-indigo-700"
                      : "text-slate-700 hover:bg-slate-100 hover:text-slate-900"
                  }`}
                >
                  <span className="flex items-center gap-2.5">
                    <NavIcon name={topItem.icon} className="h-4 w-4 shrink-0" />
                    <span>{t.nav[topItem.labelKey]}</span>
                  </span>
                  <ChevronDown
                    className={`h-4 w-4 shrink-0 text-slate-400 transition-transform duration-150 ${
                      isExpanded ? "rotate-180 text-indigo-600" : ""
                    }`}
                  />
                </button>
              ) : (
                <Link
                  href={topItem.href || "#"}
                  onClick={onCloseMobile}
                  className={`flex items-center gap-2.5 rounded-xl px-3 py-2.5 text-sm font-semibold transition ${
                    topActive
                      ? "bg-indigo-50 text-indigo-700"
                      : "text-slate-700 hover:bg-slate-100"
                  }`}
                >
                  <NavIcon name={topItem.icon} className="h-4 w-4 shrink-0" />
                  <span>{t.nav[topItem.labelKey]}</span>
                </Link>
              )}

              {/* Cascading children inside left drawer */}
              {hasChildren && isExpanded && (
                <div className="ml-3.5 space-y-0.5 border-l border-slate-200 pl-2.5 pt-0.5">
                  {topItem.children!.map((child) => {
                    const childHasSub = Boolean(child.children && child.children.length > 0);
                    const childExpanded = Boolean(expandedIds[child.id]);
                    const childActive = hasActiveDescendant(child, pathname, searchStr);

                    if (!childHasSub) {
                      const leafActive = isHrefActive(child.href, pathname, searchStr);
                      return (
                        <Link
                          key={child.id}
                          href={child.href || "#"}
                          onClick={onCloseMobile}
                          className={`flex items-center gap-2 rounded-lg px-2.5 py-2 text-sm transition ${
                            leafActive
                              ? "bg-indigo-50 font-semibold text-indigo-700"
                              : "font-medium text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                          }`}
                        >
                          <NavIcon name={child.icon} className="h-3.5 w-3.5 shrink-0 opacity-75" />
                          <span>{t.nav[child.labelKey]}</span>
                        </Link>
                      );
                    }

                    return (
                      <div key={child.id} className="space-y-0.5">
                        <button
                          type="button"
                          onClick={() => toggleGroup(child.id)}
                          aria-expanded={childExpanded}
                          className={`flex w-full items-center justify-between rounded-lg px-2.5 py-2 text-left text-sm font-medium transition ${
                            childActive
                              ? "text-indigo-700"
                              : "text-slate-700 hover:bg-slate-100 hover:text-slate-900"
                          }`}
                        >
                          <span className="flex items-center gap-2">
                            <NavIcon name={child.icon} className="h-3.5 w-3.5 shrink-0 opacity-80" />
                            <span>{t.nav[child.labelKey]}</span>
                          </span>
                          <ChevronRight
                            className={`h-3.5 w-3.5 shrink-0 text-slate-400 transition-transform duration-150 ${
                              childExpanded ? "rotate-90 text-indigo-600" : ""
                            }`}
                          />
                        </button>

                        {childExpanded && (
                          <div className="ml-3 space-y-0.5 border-l border-slate-200 pl-2.5">
                            {child.children!.map((leaf) => {
                              const leafActive = isHrefActive(leaf.href, pathname, searchStr);
                              return (
                                <Link
                                  key={leaf.id}
                                  href={leaf.href || "#"}
                                  onClick={onCloseMobile}
                                  className={`block rounded-lg px-2.5 py-1.5 text-xs sm:text-sm transition ${
                                    leafActive
                                      ? "bg-indigo-50 font-semibold text-indigo-700"
                                      : "font-medium text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                                  }`}
                                >
                                  {t.nav[leaf.labelKey]}
                                </Link>
                              );
                            })}
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          );
        })}
      </div>
    );
  };

  const identityTitle =
    session?.accountType === "SYSTEM_ADMIN"
      ? t.enums.accountType.SYSTEM_ADMIN
      : company?.name || t.enums.accountType.COMPANY_ACCOUNT;

  const identityEmail = session?.email || "";
  const identitySubtitle =
    session?.accountType === "COMPANY_ACCOUNT"
      ? formatCompanyPdfIdentificationLine(company) || identityEmail
      : identityEmail;
  const brandColor =
    session?.accountType === "COMPANY_ACCOUNT" &&
    companySettings?.brandPrimaryColor &&
    isValidHexColor(companySettings.brandPrimaryColor)
      ? companySettings.brandPrimaryColor
      : null;

  return (
    <>
      {/* Desktop Left Drawer */}
      <aside
        className={`sticky top-0 hidden h-dvh shrink-0 flex-col border-r border-slate-200 bg-white transition-[width] duration-200 lg:flex ${
          collapsed ? "w-[72px]" : "w-[272px]"
        }`}
      >
        <div
          className={`flex h-16 shrink-0 items-center border-b border-slate-200 px-3 ${
            collapsed ? "justify-center" : "justify-between px-4"
          }`}
        >
          {!collapsed && (
            <Link
              href={session?.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard"}
              className="flex items-center gap-2.5 overflow-hidden"
            >
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-indigo-600 text-sm font-bold text-white shadow-xs">
                FC
              </div>
              <div className="min-w-0">
                <p className="truncate text-sm font-bold tracking-tight text-slate-900">
                  {t.brand.name}
                </p>
                <p className="truncate text-[11px] font-medium text-slate-400">
                  {session?.accountType === "SYSTEM_ADMIN"
                    ? t.brand.adminSubtitle
                    : t.brand.subtitle}
                </p>
              </div>
            </Link>
          )}
          <button
            type="button"
            onClick={onToggleCollapse}
            title={collapsed ? t.common.expandSidebar : t.common.collapseSidebar}
            aria-label={collapsed ? t.common.expandSidebar : t.common.collapseSidebar}
            className="rounded-lg p-1.5 text-slate-500 transition hover:bg-slate-100 hover:text-slate-900"
          >
            {collapsed ? (
              <PanelLeftOpen className="h-5 w-5" />
            ) : (
              <PanelLeftClose className="h-5 w-5" />
            )}
          </button>
        </div>

        <div className="flex-1 overflow-y-auto overflow-x-visible">
          {renderDrawerItems(collapsed)}
        </div>

        <div className="shrink-0 border-t border-slate-200 p-3">
          {!collapsed ? (
            <div className="flex items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2.5">
              {session?.accountType === "COMPANY_ACCOUNT" ? (
                <Link
                  href="/company-profile"
                  title={t.nav.companyProfile}
                  className="flex min-w-0 flex-1 items-center gap-2.5 rounded-lg transition hover:opacity-85"
                >
                  {companyLogoUrl ? (
                    /* eslint-disable-next-line @next/next/no-img-element */
                    <img
                      src={companyLogoUrl}
                      alt={company?.name || "Logo"}
                      className="h-8 w-8 shrink-0 rounded-lg border border-slate-200 bg-white object-contain p-0.5"
                    />
                  ) : (
                    <div
                      className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-indigo-600 text-[11px] font-bold text-white"
                      style={brandColor ? { backgroundColor: brandColor } : undefined}
                    >
                      {(company?.name || "FC").slice(0, 2).toUpperCase()}
                    </div>
                  )}
                  <div className="min-w-0">
                    <p className="truncate text-xs font-semibold text-slate-900">
                      {identityTitle}
                    </p>
                    <p className="truncate text-[11px] text-slate-500">{identitySubtitle}</p>
                  </div>
                </Link>
              ) : (
                <div className="min-w-0">
                  <p className="truncate text-xs font-semibold text-slate-900">{identityTitle}</p>
                  <p className="truncate text-[11px] text-slate-500">{identityEmail}</p>
                </div>
              )}
              <div className="flex shrink-0 items-center gap-0.5">
                <button
                  type="button"
                  onClick={onOpenCredentials}
                  title={t.auth.myCredentialsAction}
                  aria-label={t.auth.myCredentialsAction}
                  className="rounded-lg p-1.5 text-slate-500 transition hover:bg-indigo-50 hover:text-indigo-700"
                >
                  <KeyRound className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={logout}
                  title={t.common.signOut}
                  className="rounded-lg p-1.5 text-slate-500 transition hover:bg-rose-50 hover:text-rose-600"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </div>
            </div>
          ) : (
            <div className="flex flex-col items-center gap-1">
              <button
                type="button"
                onClick={onOpenCredentials}
                title={t.auth.myCredentialsAction}
                aria-label={t.auth.myCredentialsAction}
                className="flex h-10 w-full items-center justify-center rounded-xl text-slate-500 transition hover:bg-indigo-50 hover:text-indigo-700"
              >
                <KeyRound className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={logout}
                title={t.common.signOut}
                className="flex h-10 w-full items-center justify-center rounded-xl text-slate-500 transition hover:bg-rose-50 hover:text-rose-600"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </div>
          )}
        </div>
      </aside>

      {/* Mobile Slide-Over Left Drawer */}
      <div
        className={`fixed inset-0 z-50 lg:hidden ${
          mobileOpen ? "pointer-events-auto" : "pointer-events-none"
        }`}
        aria-hidden={!mobileOpen}
      >
        <div
          onClick={onCloseMobile}
          className={`fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] transition-opacity duration-200 ${
            mobileOpen ? "opacity-100" : "opacity-0"
          }`}
        />
        <aside
          className={`fixed inset-y-0 left-0 flex w-72 max-w-[85vw] flex-col bg-white shadow-2xl transition-transform duration-200 ease-out ${
            mobileOpen ? "translate-x-0" : "-translate-x-full"
          }`}
        >
          <div className="flex h-16 shrink-0 items-center justify-between border-b border-slate-200 px-4">
            <Link
              href={session?.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard"}
              onClick={onCloseMobile}
              className="flex items-center gap-2.5"
            >
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-600 text-sm font-bold text-white">
                FC
              </div>
              <div>
                <p className="text-sm font-bold text-slate-900">{t.brand.name}</p>
                <p className="text-[11px] font-medium text-slate-400">
                  {session?.accountType === "SYSTEM_ADMIN"
                    ? t.brand.adminSubtitle
                    : t.brand.subtitle}
                </p>
              </div>
            </Link>
            <button
              type="button"
              onClick={onCloseMobile}
              aria-label={t.common.close}
              className="rounded-lg p-1.5 text-slate-500 transition hover:bg-slate-100 hover:text-slate-900"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <div className="flex-1 overflow-y-auto">{renderDrawerItems(false)}</div>

          <div className="shrink-0 border-t border-slate-200 p-3">
            {session?.accountType === "COMPANY_ACCOUNT" ? (
              <Link
                href="/company-profile"
                onClick={onCloseMobile}
                className="mb-2 flex items-center gap-2.5 rounded-xl bg-slate-50 px-3 py-2.5 transition hover:bg-indigo-50/60"
              >
                {companyLogoUrl ? (
                  /* eslint-disable-next-line @next/next/no-img-element */
                  <img
                    src={companyLogoUrl}
                    alt={company?.name || "Logo"}
                    className="h-8 w-8 shrink-0 rounded-lg border border-slate-200 bg-white object-contain p-0.5"
                  />
                ) : (
                  <div
                    className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-indigo-600 text-[11px] font-bold text-white"
                    style={brandColor ? { backgroundColor: brandColor } : undefined}
                  >
                    {(company?.name || "FC").slice(0, 2).toUpperCase()}
                  </div>
                )}
                <div className="min-w-0">
                  <p className="truncate text-xs font-semibold text-slate-900">{identityTitle}</p>
                  <p className="truncate text-[11px] text-slate-500">{identitySubtitle}</p>
                </div>
              </Link>
            ) : (
              <div className="mb-2 rounded-xl bg-slate-50 px-3 py-2.5">
                <p className="truncate text-xs font-semibold text-slate-900">{identityTitle}</p>
                <p className="truncate text-[11px] text-slate-500">{identityEmail}</p>
              </div>
            )}
            <button
              type="button"
              onClick={() => {
                onCloseMobile();
                onOpenCredentials();
              }}
              className="mb-2 flex w-full items-center justify-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-2 text-sm font-semibold text-indigo-700 transition hover:bg-indigo-100"
            >
              <KeyRound className="h-4 w-4" />
              <span>{t.auth.myCredentialsAction}</span>
            </button>
            <button
              type="button"
              onClick={() => {
                onCloseMobile();
                logout();
              }}
              className="flex w-full items-center justify-center gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-sm font-medium text-rose-700 transition hover:bg-rose-100"
            >
              <LogOut className="h-4 w-4" />
              <span>{t.common.signOut}</span>
            </button>
          </div>
        </aside>
      </div>
    </>
  );
}
