"use client";

import React, { Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Eye, EyeOff } from "lucide-react";
import { desktopSetupApi } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";
import { isDesktopMode } from "@/lib/desktop-runtime";
import { useLocale } from "@/lib/i18n";
import { ApiError } from "@/lib/api-client";
import { LanguageSwitcher } from "@/components/ui/LanguageSwitcher";
import { FormField, inputClassName } from "@/components/ui/FormField";

function LoginContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const expired = searchParams.get("expired") === "1";

  const { session, isLoading, login } = useAuth();
  const { t } = useLocale();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (isLoading) return;
    if (session) {
      router.replace(
        session.accountType === "SYSTEM_ADMIN" ? "/admin/companies" : "/dashboard"
      );
      return;
    }
    if (!isDesktopMode()) return;

    let active = true;
    desktopSetupApi
      .status()
      .then((res) => {
        if (active && !res.initialized) {
          router.replace("/setup");
        }
      })
      .catch(() => {
        // stay on login if setup status probe fails
      });

    return () => {
      active = false;
    };
  }, [isLoading, router, session]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setFieldErrors({});
    setSubmitting(true);
    try {
      await login({ email: email.trim(), password });
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        setErrorMsg(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-dvh flex-col bg-slate-50 lg:flex-row">
      {/* Left Brand Showcase (Desktop) */}
      <div className="hidden flex-col justify-between bg-slate-900 p-10 text-white lg:flex lg:w-[44%] xl:w-[42%]">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-500 text-sm font-bold text-white shadow-md">
            FC
          </div>
          <div>
            <p className="text-base font-bold tracking-tight">{t.brand.name}</p>
            <p className="text-xs text-slate-400">{t.brand.subtitle}</p>
          </div>
        </div>

        <div className="max-w-md space-y-4">
          <span className="inline-flex items-center rounded-full bg-indigo-500/15 px-3 py-1 text-xs font-semibold text-indigo-300 ring-1 ring-inset ring-indigo-500/30">
            SaaS Multi-Tenant
          </span>
          <h1 className="text-3xl font-bold leading-tight tracking-tight text-white">
            {t.auth.heroTitle}
          </h1>
          <p className="text-sm leading-relaxed text-slate-300">
            {t.auth.heroDescription}
          </p>
        </div>

        <p className="text-xs text-slate-500">
          © {new Date().getFullYear()} {t.brand.name}
        </p>
      </div>

      {/* Right Login Panel */}
      <div className="flex flex-1 flex-col justify-between p-5 sm:p-8 lg:p-12">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5 lg:hidden">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-600 text-xs font-bold text-white">
              FC
            </div>
            <span className="text-sm font-bold text-slate-900">{t.brand.name}</span>
          </div>
          <div className="ml-auto">
            <LanguageSwitcher />
          </div>
        </div>

        <div className="mx-auto my-8 w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          <div className="mb-6">
            <h2 className="text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">
              {t.auth.title}
            </h2>
            <p className="mt-1 text-sm text-slate-500">{t.auth.subtitle}</p>
          </div>

          {expired && !errorMsg && (
            <div className="mb-4 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-sm font-medium text-amber-800">
              {t.auth.sessionExpired}
            </div>
          )}

          {errorMsg && (
            <div className="mb-4 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm font-medium text-rose-700">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <FormField label={t.auth.emailLabel} error={fieldErrors.email} required>
              <input
                type="email"
                required
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder={t.auth.emailPlaceholder}
                className={inputClassName}
              />
            </FormField>

            <FormField label={t.auth.passwordLabel} error={fieldErrors.password} required>
              <div className="relative">
                <input
                  type={showPassword ? "text" : "password"}
                  required
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={t.auth.passwordPlaceholder}
                  className={`${inputClassName} pr-10`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-md p-1 text-slate-400 hover:text-slate-700"
                  aria-label="Toggle password visibility"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" />
                  ) : (
                    <Eye className="h-4 w-4" />
                  )}
                </button>
              </div>
            </FormField>

            <button
              type="submit"
              disabled={submitting}
              className="mt-2 flex w-full items-center justify-center rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500 disabled:opacity-60"
            >
              {submitting ? t.auth.signingIn : t.auth.signIn}
            </button>
          </form>
        </div>

        <div className="text-center text-xs text-slate-400 lg:text-left">
          {t.brand.name} · {t.brand.subtitle}
        </div>
      </div>
    </div>
  );
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-dvh items-center justify-center bg-slate-50">
          <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
        </div>
      }
    >
      <LoginContent />
    </Suspense>
  );
}
