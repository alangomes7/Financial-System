"use client";

import React, { useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useAuth } from "@/lib/auth-context";
import { UserNav } from "@/components/user-nav";

type NavIconName =
  | "dashboard"
  | "customers"
  | "products"
  | "sales"
  | "receivables"
  | "reminders"
  | "expenses"
  | "payables"
  | "payments"
  | "reports"
  | "settings"
  | "companies";

interface NavItem {
  href: string;
  label: string;
  icon: NavIconName;
}

const COMPANY_NAV_ITEMS: readonly NavItem[] = [
  { href: "/", label: "Visão geral", icon: "dashboard" },
  { href: "/customers", label: "Clientes", icon: "customers" },
  { href: "/products", label: "Produtos", icon: "products" },
  { href: "/sales", label: "Vendas", icon: "sales" },
  { href: "/receivables", label: "Recebíveis", icon: "receivables" },
  { href: "/reminders", label: "Lembretes", icon: "reminders" },
  { href: "/expenses", label: "Despesas", icon: "expenses" },
  { href: "/payables", label: "Pagáveis", icon: "payables" },
  { href: "/payments", label: "Pagamentos", icon: "payments" },
  { href: "/reports", label: "Relatórios", icon: "reports" },
  { href: "/settings", label: "Configurações", icon: "settings" },
];

const ADMIN_NAV_ITEMS: readonly NavItem[] = [
  { href: "/admin/companies", label: "Empresas", icon: "companies" },
  { href: "/admin/settings/whatsapp", label: "Configurações", icon: "settings" },
];

function NavIcon({ name, className }: { name: NavIconName; className: string }) {
  const commonProps = {
    "aria-hidden": true as const,
    className,
    viewBox: "0 0 24 24",
    fill: "none",
    stroke: "currentColor",
    strokeWidth: 1.75,
    strokeLinecap: "round" as const,
    strokeLinejoin: "round" as const,
  };

  switch (name) {
    case "dashboard":
      return (
        <svg {...commonProps}>
          <rect x="3" y="3" width="7" height="9" rx="1" />
          <rect x="14" y="3" width="7" height="5" rx="1" />
          <rect x="14" y="12" width="7" height="9" rx="1" />
          <rect x="3" y="16" width="7" height="5" rx="1" />
        </svg>
      );
    case "customers":
      return (
        <svg {...commonProps}>
          <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
          <circle cx="9" cy="7" r="4" />
          <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
          <path d="M16 3.13a4 4 0 0 1 0 7.75" />
        </svg>
      );
    case "products":
      return (
        <svg {...commonProps}>
          <path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z" />
          <path d="m3.3 7 8.7 5 8.7-5" />
          <path d="M12 22V12" />
        </svg>
      );
    case "sales":
      return (
        <svg {...commonProps}>
          <circle cx="8" cy="21" r="1" />
          <circle cx="19" cy="21" r="1" />
          <path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12" />
        </svg>
      );
    case "receivables":
      return (
        <svg {...commonProps}>
          <path d="M12 2v20" />
          <path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" />
        </svg>
      );
    case "reminders":
      return (
        <svg {...commonProps}>
          <path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z" />
        </svg>
      );
    case "expenses":
      return (
        <svg {...commonProps}>
          <path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z" />
          <path d="M8 7h8" />
          <path d="M8 11h8" />
          <path d="M8 15h5" />
        </svg>
      );
    case "payables":
      return (
        <svg {...commonProps}>
          <rect x="2" y="5" width="20" height="14" rx="2" />
          <path d="M2 10h20" />
        </svg>
      );
    case "payments":
      return (
        <svg {...commonProps}>
          <path d="M17 11l-5-5-5 5" />
          <path d="M12 6v12" />
          <path d="M5 19h14" />
        </svg>
      );
    case "reports":
      return (
        <svg {...commonProps}>
          <path d="M3 3v18h18" />
          <path d="M18 17V9" />
          <path d="M13 17V5" />
          <path d="M8 17v-3" />
        </svg>
      );
    case "settings":
      return (
        <svg {...commonProps}>
          <circle cx="12" cy="12" r="3" />
          <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z" />
        </svg>
      );
    case "companies":
      return (
        <svg {...commonProps}>
          <path d="M3 21h18" />
          <path d="M9 8h1" />
          <path d="M9 12h1" />
          <path d="M9 16h1" />
          <path d="M14 8h1" />
          <path d="M14 12h1" />
          <path d="M14 16h1" />
          <path d="M5 21V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16" />
        </svg>
      );
  }
}

export function AppNavigation() {
  const { isAuthenticated, account, accountType, logout } = useAuth();
  const pathname = usePathname();
  const [collapsed, setCollapsed] = useState(
    () => typeof window !== "undefined" && window.localStorage.getItem("financial-sidebar-collapsed") === "true",
  );

  const toggleCollapsed = () => {
    setCollapsed((current) => {
      const next = !current;
      window.localStorage.setItem("financial-sidebar-collapsed", String(next));
      return next;
    });
  };

  if (pathname === "/login" || pathname === "/admin/login" || !isAuthenticated || !account) {
    return null;
  }

  const navItems =
    accountType === "SYSTEM_ADMINISTRATOR"
      ? ADMIN_NAV_ITEMS
      : accountType === "COMPANY"
        ? COMPANY_NAV_ITEMS
        : [];

  if (navItems.length === 0) {
    return null;
  }

  const isActive = (href: string) =>
    href === "/" ? pathname === "/" : pathname === href || pathname.startsWith(`${href}/`);

  return (
    <>
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-md focus:bg-zinc-900 focus:px-3 focus:py-2 focus:text-sm focus:font-medium focus:text-white print:hidden"
      >
        Pular para o conteúdo principal
      </a>

      <aside
        data-testid="app-sidebar"
        aria-label="Menu lateral"
        className={`flex shrink-0 flex-col border-b border-zinc-200 bg-white transition-[width] duration-200 ease-in-out md:sticky md:top-0 md:h-screen md:border-r md:border-b-0 print:hidden ${collapsed ? "w-16" : "w-full md:w-60 lg:w-64"}`}
      >
        <div className={`shrink-0 border-b border-zinc-200 py-4 ${collapsed ? "px-2" : "px-4"}`}>
          <div className={`mb-3 flex items-center ${collapsed ? "justify-center" : "justify-between gap-2"}`}>
          <Link
            href={accountType === "SYSTEM_ADMINISTRATOR" ? "/admin/companies" : "/"}
            className={`block truncate text-xs font-bold uppercase tracking-wider text-zinc-500 transition-colors hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 ${collapsed ? "sr-only" : ""}`}
          >
            Gestão Financeira
          </Link>
          <button type="button" data-testid="sidebar-toggle" aria-label={collapsed ? "Expandir menu lateral" : "Recolher menu lateral"} title={collapsed ? "Expandir menu lateral" : "Recolher menu lateral"} aria-expanded={!collapsed} onClick={toggleCollapsed} className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md text-zinc-500 transition-colors hover:bg-zinc-100 hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900">
            <svg aria-hidden="true" className="h-5 w-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.75} strokeLinecap="round" strokeLinejoin="round">
              {collapsed ? <><rect x="3" y="4" width="18" height="16" rx="2" /><path d="M9 4v16" /><path d="m14 9 3 3-3 3" /></> : <><rect x="3" y="4" width="18" height="16" rx="2" /><path d="M9 4v16" /><path d="m6 9 3 3-3 3" /></>}
            </svg>
          </button>
          </div>
          <UserNav collapsed={collapsed} />
          {!collapsed && <button type="button" data-testid="sidebar-logout" onClick={logout} className="mt-3 flex w-full items-center justify-center gap-2 rounded-lg border border-zinc-300 bg-white px-3 py-2 text-sm font-medium text-zinc-700 shadow-xs transition-colors hover:border-red-200 hover:bg-red-50 hover:text-red-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900">
            <svg aria-hidden="true" className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.75} strokeLinecap="round" strokeLinejoin="round"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" /><polyline points="16 17 21 12 16 7" /><line x1="21" y1="12" x2="9" y2="12" /></svg>
            <span>Sair</span>
          </button>}
        </div>

        <nav aria-label="Navegação principal" className={`flex-1 overflow-y-auto py-4 ${collapsed ? "px-2" : "px-3"}`}>
          <ul className="flex flex-col gap-1">
            {navItems.map((item) => {
              const active = isActive(item.href);
              return (
                <li key={item.href}>
                  <Link
                    href={item.href}
                    title={collapsed ? item.label : undefined}
                    aria-current={active ? "page" : undefined}
                    className={`group flex min-w-0 items-center rounded-lg py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 ${collapsed ? "justify-center px-0" : "gap-2.5 px-3"} ${
                      active
                        ? "bg-zinc-900 text-white shadow-xs"
                        : "text-zinc-700 hover:bg-zinc-100 hover:text-zinc-900"
                    }`}
                  >
                    <NavIcon
                      name={item.icon}
                      className={`h-4 w-4 shrink-0 ${
                        active ? "text-white" : "text-zinc-400 group-hover:text-zinc-700"
                      }`}
                    />
                    <span className={collapsed ? "sr-only" : "truncate"}>{item.label}</span>
                  </Link>
                </li>
              );
            })}
          </ul>
        </nav>

      </aside>
    </>
  );
}
