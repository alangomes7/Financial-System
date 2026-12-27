"use client";

import React, { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { usePathname, useSearchParams } from "next/navigation";
import { ChevronDown, ChevronRight } from "lucide-react";
import {
  hasActiveDescendant,
  isHrefActive,
  type NavItem,
} from "@/lib/navigation";
import { useLocale } from "@/lib/i18n";
import { NavIcon } from "./NavIcon";

export function TopCascadeMenu({ items }: { items: NavItem[] }) {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const searchStr = searchParams.toString();
  const { t } = useLocale();

  const routeKey = `${pathname}?${searchStr}`;
  const [menuState, setMenuState] = useState<{
    routeKey: string;
    topId: string | null;
    subId: string | null;
  }>({ routeKey, topId: null, subId: null });
  const openTopId = menuState.routeKey === routeKey ? menuState.topId : null;
  const openSubId = menuState.routeKey === routeKey ? menuState.subId : null;
  const setOpenTopId = (topId: string | null) =>
    setMenuState({ routeKey, topId, subId: null });
  const setOpenSubId = (subId: string | null) =>
    setMenuState((prev) => ({
      routeKey,
      topId: prev.routeKey === routeKey ? prev.topId : null,
      subId,
    }));
  const containerRef = useRef<HTMLDivElement>(null);
  const closeTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const clearCloseTimer = () => {
    if (closeTimerRef.current) {
      clearTimeout(closeTimerRef.current);
      closeTimerRef.current = null;
    }
  };

  const scheduleClose = () => {
    clearCloseTimer();
    closeTimerRef.current = setTimeout(() => {
      setMenuState((prev) => ({ ...prev, topId: null, subId: null }));
    }, 160);
  };

  useEffect(() => {
    const onDocMouseDown = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setMenuState((prev) => ({ ...prev, topId: null, subId: null }));
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        setMenuState((prev) => ({ ...prev, topId: null, subId: null }));
      }
    };
    document.addEventListener("mousedown", onDocMouseDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      clearCloseTimer();
      document.removeEventListener("mousedown", onDocMouseDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, []);

  return (
    <nav
      ref={containerRef}
      aria-label="Top cascading navigation"
      className="hidden items-center gap-1 lg:flex"
      onMouseLeave={scheduleClose}
      onMouseEnter={clearCloseTimer}
    >
      {items.map((topItem) => {
        const isOpen = openTopId === topItem.id;
        const isActive = hasActiveDescendant(topItem, pathname, searchStr);
        const hasChildren = Boolean(topItem.children && topItem.children.length > 0);

        return (
          <div
            key={topItem.id}
            className="relative"
            onMouseEnter={() => {
              clearCloseTimer();
              setOpenTopId(topItem.id);
              setOpenSubId(null);
            }}
          >
            {hasChildren ? (
              <button
                type="button"
                onClick={() => {
                  setOpenTopId(isOpen ? null : topItem.id);
                  setOpenSubId(null);
                }}
                aria-expanded={isOpen}
                className={`inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-sm font-medium transition ${
                  isActive || isOpen
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                }`}
              >
                <NavIcon name={topItem.icon} className="h-4 w-4 shrink-0" />
                <span>{t.nav[topItem.labelKey]}</span>
                <ChevronDown
                  className={`h-3.5 w-3.5 transition-transform duration-150 ${
                    isOpen ? "rotate-180" : ""
                  }`}
                />
              </button>
            ) : (
              <Link
                href={topItem.href || "#"}
                className={`inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-sm font-medium transition ${
                  isActive
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                }`}
              >
                <NavIcon name={topItem.icon} className="h-4 w-4 shrink-0" />
                <span>{t.nav[topItem.labelKey]}</span>
              </Link>
            )}

            {/* First-level dropdown */}
            {hasChildren && isOpen && (
              <div className="animate-dropdown absolute left-0 top-full z-50 mt-1.5 min-w-[220px] rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl ring-1 ring-slate-900/5">
                {topItem.children!.map((child) => {
                  const childHasSub = Boolean(child.children && child.children.length > 0);
                  const childOpen = openSubId === child.id;
                  const childActive = hasActiveDescendant(child, pathname, searchStr);

                  return (
                    <div
                      key={child.id}
                      className="relative"
                      onMouseEnter={() => {
                        clearCloseTimer();
                        setOpenSubId(childHasSub ? child.id : null);
                      }}
                    >
                      {childHasSub ? (
                        <div className="flex items-center">
                          <Link
                            href={child.href || "#"}
                            onClick={() => {
                              setOpenTopId(null);
                              setOpenSubId(null);
                            }}
                            className={`flex flex-1 items-center justify-between gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${
                              childActive || childOpen
                                ? "bg-indigo-50 text-indigo-700"
                                : "text-slate-700 hover:bg-slate-100 hover:text-slate-900"
                            }`}
                          >
                            <span className="flex items-center gap-2">
                              <NavIcon name={child.icon} className="h-4 w-4 shrink-0 opacity-80" />
                              <span>{t.nav[child.labelKey]}</span>
                            </span>
                            <ChevronRight className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                          </Link>
                        </div>
                      ) : (
                        <Link
                          href={child.href || "#"}
                          onClick={() => {
                            setOpenTopId(null);
                            setOpenSubId(null);
                          }}
                          className={`flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition ${
                            isHrefActive(child.href, pathname, searchStr)
                              ? "bg-indigo-50 text-indigo-700"
                              : "text-slate-700 hover:bg-slate-100 hover:text-slate-900"
                          }`}
                        >
                          <NavIcon name={child.icon} className="h-4 w-4 shrink-0 opacity-80" />
                          <span>{t.nav[child.labelKey]}</span>
                        </Link>
                      )}

                      {/* Second-level cascading flyout */}
                      {childHasSub && childOpen && (
                        <div className="animate-dropdown absolute left-full top-0 z-50 ml-1.5 min-w-[210px] rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl ring-1 ring-slate-900/5">
                          {child.children!.map((leaf) => {
                            const leafActive = isHrefActive(leaf.href, pathname, searchStr);
                            return (
                              <Link
                                key={leaf.id}
                                href={leaf.href || "#"}
                                onClick={() => {
                                  setOpenTopId(null);
                                  setOpenSubId(null);
                                }}
                                className={`block rounded-lg px-3 py-2 text-sm transition ${
                                  leafActive
                                    ? "bg-indigo-50 font-semibold text-indigo-700"
                                    : "font-medium text-slate-700 hover:bg-slate-100 hover:text-slate-900"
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
    </nav>
  );
}
