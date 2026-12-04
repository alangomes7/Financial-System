"use client";

import React, { useCallback, useEffect, useId, useRef, useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useAuth } from "@/lib/auth-context";
import { UserNav } from "@/components/user-nav";

interface NavItem {
  href: string;
  label: string;
}

const COMPANY_NAV_ITEMS: readonly NavItem[] = [
  { href: "/", label: "Visão geral" },
  { href: "/customers", label: "Clientes" },
  { href: "/suppliers", label: "Fornecedores" },
  { href: "/products", label: "Produtos" },
  { href: "/sales", label: "Vendas" },
  { href: "/receivables", label: "Recebíveis" },
  { href: "/negotiations", label: "Negociações" },
  { href: "/expenses", label: "Despesas" },
  { href: "/payables", label: "Pagáveis" },
  { href: "/payments", label: "Pagamentos" },
  { href: "/reports", label: "Relatórios" },
  { href: "/payroll", label: "Folha" },
  { href: "/settings", label: "Configurações" },
];

const ADMIN_NAV_ITEMS: readonly NavItem[] = [{ href: "/admin/companies", label: "Empresas" }];

export function AppNavigation() {
  const { isAuthenticated, accountType } = useAuth();
  const pathname = usePathname();
  const [openForPathname, setOpenForPathname] = useState<string | null>(null);
  const drawerOpen = openForPathname === pathname;

  const drawerId = useId();
  const drawerTitleId = useId();
  const triggerButtonRef = useRef<HTMLButtonElement | null>(null);
  const closeButtonRef = useRef<HTMLButtonElement | null>(null);
  const shouldRestoreFocusRef = useRef(false);

  const closeDrawer = useCallback((restoreFocus: boolean) => {
    shouldRestoreFocusRef.current = restoreFocus;
    setOpenForPathname(null);
  }, []);

  useEffect(() => {
    if (drawerOpen) {
      closeButtonRef.current?.focus();
      const previousOverflow = document.body.style.overflow;
      document.body.style.overflow = "hidden";

      const handleKeyDown = (event: KeyboardEvent) => {
        if (event.key === "Escape") {
          event.preventDefault();
          closeDrawer(true);
        }
      };

      window.addEventListener("keydown", handleKeyDown);
      return () => {
        window.removeEventListener("keydown", handleKeyDown);
        document.body.style.overflow = previousOverflow;
      };
    }

    if (shouldRestoreFocusRef.current) {
      shouldRestoreFocusRef.current = false;
      triggerButtonRef.current?.focus();
    }
  }, [drawerOpen, closeDrawer]);

  if (pathname === "/login" || pathname === "/admin/login") {
    return null;
  }

  const navItems =
    accountType === "SYSTEM_ADMINISTRATOR"
      ? ADMIN_NAV_ITEMS
      : accountType === "COMPANY"
        ? COMPANY_NAV_ITEMS
        : [];

  const isActive = (href: string) => (href === "/" ? pathname === "/" : pathname.startsWith(href));

  return (
    <>
      <header className="sticky top-0 z-30 border-b border-zinc-200 bg-white print:hidden">
        <a
          href="#main-content"
          className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:rounded-md focus:bg-zinc-900 focus:px-3 focus:py-2 focus:text-sm focus:font-medium focus:text-white"
        >
          Pular para o conteúdo principal
        </a>

        <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
          <div className="flex items-center gap-3 min-w-0">
            {isAuthenticated && navItems.length > 0 && (
              <button
                ref={triggerButtonRef}
                type="button"
                aria-label="Abrir menu de navegação"
                aria-expanded={drawerOpen}
                aria-controls={drawerId}
                onClick={() => (drawerOpen ? closeDrawer(true) : setOpenForPathname(pathname))}
                className="inline-flex items-center gap-2 rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-xs font-medium text-zinc-700 transition-colors hover:bg-zinc-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
              >
                <svg
                  aria-hidden="true"
                  className="h-4 w-4"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth={2}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <line x1="3" y1="6" x2="21" y2="6" />
                  <line x1="3" y1="12" x2="21" y2="12" />
                  <line x1="3" y1="18" x2="21" y2="18" />
                </svg>
                <span>Menu</span>
              </button>
            )}
            <Link
              href={accountType === "SYSTEM_ADMINISTRATOR" ? "/admin/companies" : "/"}
              className="text-sm font-bold tracking-tight text-zinc-900 whitespace-nowrap"
            >
              Gestão Financeira
            </Link>
          </div>

          <div className="flex shrink-0 items-center gap-3">
            <UserNav />
          </div>
        </div>
      </header>

      {isAuthenticated && drawerOpen && navItems.length > 0 && (
        <div className="fixed inset-0 z-50 flex print:hidden">
          <div
            className="fixed inset-0 bg-zinc-950/50"
            aria-hidden="true"
            onClick={() => closeDrawer(true)}
          />
          <aside
            id={drawerId}
            role="dialog"
            aria-modal="true"
            aria-labelledby={drawerTitleId}
            className="relative z-10 flex h-full w-72 max-w-[85vw] flex-col border-r border-zinc-200 bg-white shadow-xl"
          >
            <div className="flex h-14 shrink-0 items-center justify-between border-b border-zinc-200 px-4">
              <h2 id={drawerTitleId} className="text-sm font-semibold text-zinc-900">
                Navegação
              </h2>
              <button
                ref={closeButtonRef}
                type="button"
                aria-label="Fechar menu de navegação"
                onClick={() => closeDrawer(true)}
                className="rounded-md p-1.5 text-zinc-500 transition-colors hover:bg-zinc-100 hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
              >
                <svg
                  aria-hidden="true"
                  className="h-4 w-4"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth={2}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <line x1="18" y1="6" x2="6" y2="18" />
                  <line x1="6" y1="6" x2="18" y2="18" />
                </svg>
              </button>
            </div>
            <nav aria-label="Navegação principal" className="flex-1 overflow-y-auto px-3 py-4">
              <ul className="flex flex-col gap-1">
                {navItems.map((item) => (
                  <li key={item.href}>
                    <Link
                      href={item.href}
                      aria-current={isActive(item.href) ? "page" : undefined}
                      onClick={() => closeDrawer(false)}
                      className={`block rounded-md px-3 py-2 text-sm font-medium transition-colors ${
                        isActive(item.href)
                          ? "bg-zinc-900 text-white"
                          : "text-zinc-700 hover:bg-zinc-100 hover:text-zinc-900"
                      }`}
                    >
                      {item.label}
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
          </aside>
        </div>
      )}
    </>
  );
}
