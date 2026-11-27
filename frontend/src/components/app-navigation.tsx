"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import { useAuth } from "@/lib/auth-context";

const NAV_ITEMS = [
  { href: "/", label: "Painel" },
  { href: "/customers", label: "Clientes" },
  { href: "/suppliers", label: "Fornecedores" },
  { href: "/products", label: "Produtos" },
  { href: "/sales", label: "Vendas" },
  { href: "/receivables", label: "A receber" },
  { href: "/expenses", label: "Despesas" },
  { href: "/payables", label: "A pagar" },
  { href: "/payments", label: "Pagamentos" },
] as const;

export function AppNavigation() {
  const pathname = usePathname();
  const { isAuthenticated, isLoading } = useAuth();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setMobileMenuOpen(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);

  if (isLoading || !isAuthenticated || pathname === "/login") {
    return null;
  }

  return (
    <header className="sticky top-0 z-30 border-b border-zinc-200 bg-white/95 backdrop-blur">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-2 focus:z-50 focus:rounded-md focus:bg-zinc-900 focus:px-3 focus:py-2 focus:text-sm focus:font-medium focus:text-white"
      >
        Pular para o conteúdo principal
      </a>
      <nav
        aria-label="Navegação principal"
        className="mx-auto flex max-w-7xl flex-col gap-2 px-4 py-3 sm:px-6 lg:px-8"
      >
        <div className="flex items-center justify-between gap-4">
          <Link
            href="/"
            className="w-fit text-sm font-semibold tracking-wide text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
          >
            Gestão Financeira
          </Link>

          <button
            type="button"
            aria-expanded={mobileMenuOpen}
            aria-controls="primary-nav-links"
            aria-label={mobileMenuOpen ? "Fechar menu de navegação" : "Abrir menu de navegação"}
            onClick={() => setMobileMenuOpen((open) => !open)}
            className="inline-flex items-center justify-center rounded-md border border-zinc-300 px-3 py-1.5 text-sm font-medium text-zinc-700 hover:bg-zinc-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 md:hidden"
          >
            {mobileMenuOpen ? "Fechar" : "Menu"}
          </button>
        </div>

        <div
          id="primary-nav-links"
          className={`${
            mobileMenuOpen ? "flex flex-col" : "hidden"
          } gap-1 pt-1 md:flex md:flex-row md:flex-wrap md:items-center md:pt-0`}
        >
          {NAV_ITEMS.map(({ href, label }) => {
            const isCurrent = pathname === href;
            return (
              <Link
                key={href}
                href={href}
                aria-current={isCurrent ? "page" : undefined}
                onClick={() => setMobileMenuOpen(false)}
                className={`shrink-0 rounded-md px-3 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 ${
                  isCurrent
                    ? "bg-zinc-900 text-white"
                    : "text-zinc-600 hover:bg-zinc-100 hover:text-zinc-900"
                }`}
              >
                {label}
              </Link>
            );
          })}
        </div>
      </nav>
    </header>
  );
}
