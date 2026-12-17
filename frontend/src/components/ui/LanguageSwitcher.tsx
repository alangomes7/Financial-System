"use client";

import React from "react";
import { useLocale } from "@/lib/i18n";

export function LanguageSwitcher({ compact = false }: { compact?: boolean }) {
  const { locale, setLocale } = useLocale();

  return (
    <div
      className="inline-flex items-center rounded-lg border border-slate-200 bg-slate-100/80 p-0.5 text-xs font-semibold"
      role="group"
      aria-label="Language switcher"
    >
      <button
        type="button"
        onClick={() => setLocale("en")}
        className={`rounded-md px-2 py-1 transition ${
          locale === "en"
            ? "bg-white text-indigo-700 shadow-xs"
            : "text-slate-600 hover:text-slate-900"
        }`}
      >
        {compact ? "EN" : "EN"}
      </button>
      <button
        type="button"
        onClick={() => setLocale("pt-BR")}
        className={`rounded-md px-2 py-1 transition ${
          locale === "pt-BR"
            ? "bg-white text-indigo-700 shadow-xs"
            : "text-slate-600 hover:text-slate-900"
        }`}
      >
        {compact ? "PT" : "PT-BR"}
      </button>
    </div>
  );
}
