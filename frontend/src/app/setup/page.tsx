"use client";

import React, { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Eye, EyeOff, HardDrive, ShieldCheck } from "lucide-react";
import { desktopSetupApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { isDesktopMode } from "@/lib/desktop-runtime";
import { isValidCtfNumber, onlyDigits } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import { AddressFields } from "@/components/ui/AddressFields";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { LanguageSwitcher } from "@/components/ui/LanguageSwitcher";
import type { AddressDto } from "@/types/api";

const TIMEZONES = [
  "America/Sao_Paulo",
  "America/Manaus",
  "America/Recife",
  "America/Fortaleza",
  "America/Belem",
  "America/Cuiaba",
  "America/Rio_Branco",
  "UTC",
];

function cleanAddress(addr: AddressDto): AddressDto | null {
  const cleaned: AddressDto = {
    postalCode: addr.postalCode?.replace(/\D/g, "") || undefined,
    street: addr.street?.trim() || undefined,
    number: addr.number?.trim() || undefined,
    complement: addr.complement?.trim() || undefined,
    neighborhood: addr.neighborhood?.trim() || undefined,
    city: addr.city?.trim() || undefined,
    state: addr.state?.trim().toUpperCase() || undefined,
  };
  return Object.values(cleaned).some(Boolean) ? cleaned : null;
}

export default function FirstRunSetupPage() {
  const router = useRouter();
  const { session, isLoading, adoptSession } = useAuth();
  const { t } = useLocale();
  const toast = useToast();

  const [checking, setChecking] = useState(true);
  const [name, setName] = useState("");
  const [cnpj, setCnpj] = useState("");
  const [cpf, setCpf] = useState("");
  const [ctfNumber, setCtfNumber] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [address, setAddress] = useState<AddressDto>({});
  const [accountEmail, setAccountEmail] = useState("");
  const [accountPassword, setAccountPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [timezone, setTimezone] = useState("America/Sao_Paulo");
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
    if (!isDesktopMode()) {
      router.replace("/login");
      return;
    }

    let active = true;
    desktopSetupApi
      .status()
      .then((res) => {
        if (!active) return;
        if (res.initialized) {
          router.replace("/login");
        } else {
          setChecking(false);
        }
      })
      .catch(() => {
        if (active) setChecking(false);
      });

    return () => {
      active = false;
    };
  }, [isLoading, router, session]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setFieldErrors({});

    if (accountPassword !== confirmPassword) {
      setFieldErrors({ confirmPassword: t.desktop.setupPasswordMismatch });
      return;
    }

    const cnpjDigits = onlyDigits(cnpj);
    const cpfDigits = onlyDigits(cpf);
    const trimmedCtf = ctfNumber.trim();
    if (!cnpjDigits && !cpfDigits) {
      setErrorMsg(t.settings.atLeastOneTaxIdRequired);
      setFieldErrors({ cnpj: t.settings.atLeastOneTaxIdRequired });
      return;
    }
    if (trimmedCtf && !isValidCtfNumber(trimmedCtf)) {
      setErrorMsg(t.settings.ctfInvalid);
      setFieldErrors({ ctfNumber: t.settings.ctfInvalid });
      return;
    }

    setSubmitting(true);
    try {
      const tokens = await desktopSetupApi.initialize({
        name: name.trim(),
        taxIdentifier: cnpjDigits || cpfDigits,
        cnpj: cnpjDigits || null,
        cpf: cpfDigits || null,
        ctfNumber: trimmedCtf || null,
        email: email.trim(),
        phone: phone.trim() || null,
        address: cleanAddress(address),
        accountEmail: accountEmail.trim(),
        accountPassword,
        timezone,
      });
      toast.success(t.desktop.setupSuccessToast);
      await adoptSession(tokens);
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

  if (checking || isLoading) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-slate-50">
        <div className="h-9 w-9 animate-spin rounded-full border-2 border-indigo-600 border-t-transparent" />
      </div>
    );
  }

  return (
    <div className="min-h-dvh bg-slate-50 px-4 py-8 sm:px-6 lg:px-8">
      <div className="mx-auto max-w-3xl">
        <div className="mb-6 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-600 text-sm font-bold text-white shadow-sm">
              FC
            </div>
            <div>
              <p className="text-base font-bold text-slate-900">{t.brand.name}</p>
              <p className="text-xs text-slate-500">{t.desktop.setupBadge}</p>
            </div>
          </div>
          <LanguageSwitcher />
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          <div className="mb-6 border-b border-slate-100 pb-5">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-indigo-700">
              <HardDrive className="h-3.5 w-3.5" />
              <span>{t.desktop.setupBadge}</span>
            </span>
            <h1 className="mt-3 text-2xl font-bold tracking-tight text-slate-900">
              {t.desktop.setupTitle}
            </h1>
            <p className="mt-1.5 text-sm text-slate-600">{t.desktop.setupSubtitle}</p>
            <div className="mt-3 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3.5 py-2 text-xs font-medium text-emerald-800">
              <ShieldCheck className="h-4 w-4 shrink-0 text-emerald-600" />
              <span>{t.desktop.setupPrivacyNote}</span>
            </div>
          </div>

          {errorMsg && (
            <div className="mb-5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-medium text-rose-700">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-6">
            <section className="space-y-4">
              <h2 className="text-sm font-bold uppercase tracking-wider text-slate-500">
                {t.desktop.setupCompanySection}
              </h2>

              <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
                {t.settings.identificationHint}
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField label={t.settings.companyName} required error={fieldErrors.name}>
                  <input
                    type="text"
                    required
                    maxLength={150}
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.settings.ctfNumber}
                  hint={t.settings.ctfHint}
                  error={fieldErrors.ctfNumber}
                >
                  <input
                    type="text"
                    maxLength={30}
                    placeholder={t.settings.ctfPlaceholder}
                    value={ctfNumber}
                    onChange={(e) => setCtfNumber(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.settings.cnpj}
                  error={fieldErrors.cnpj || fieldErrors.taxIdentifier}
                >
                  <input
                    type="text"
                    maxLength={18}
                    placeholder="00.000.000/0000-00"
                    value={cnpj}
                    onChange={(e) => setCnpj(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField label={t.settings.cpf} error={fieldErrors.cpf}>
                  <input
                    type="text"
                    maxLength={14}
                    placeholder="000.000.000-00"
                    value={cpf}
                    onChange={(e) => setCpf(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField label={t.settings.companyEmail} required error={fieldErrors.email}>
                  <input
                    type="email"
                    required
                    maxLength={150}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField label={t.settings.phone} hint={t.common.optional} error={fieldErrors.phone}>
                  <input
                    type="text"
                    maxLength={20}
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>

              <FormField label={t.settings.timezone} error={fieldErrors.timezone}>
                <select
                  value={timezone}
                  onChange={(e) => setTimezone(e.target.value)}
                  className={inputClassName}
                >
                  {TIMEZONES.map((tz) => (
                    <option key={tz} value={tz}>
                      {tz}
                    </option>
                  ))}
                </select>
              </FormField>

              <AddressFields value={address} onChange={setAddress} fieldErrors={fieldErrors} />
            </section>

            <section className="space-y-4 border-t border-slate-100 pt-5">
              <h2 className="text-sm font-bold uppercase tracking-wider text-slate-500">
                {t.desktop.setupAccountSection}
              </h2>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <FormField
                    label={t.admin.accountEmail}
                    required
                    error={fieldErrors.accountEmail}
                  >
                    <input
                      type="email"
                      required
                      maxLength={150}
                      value={accountEmail}
                      onChange={(e) => setAccountEmail(e.target.value)}
                      className={inputClassName}
                    />
                  </FormField>
                </div>

                <FormField
                  label={t.admin.accountPassword}
                  required
                  error={fieldErrors.accountPassword}
                >
                  <div className="relative">
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      minLength={8}
                      maxLength={100}
                      value={accountPassword}
                      onChange={(e) => setAccountPassword(e.target.value)}
                      className={`${inputClassName} pr-10`}
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((prev) => !prev)}
                      className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700"
                    >
                      {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                </FormField>

                <FormField
                  label={t.desktop.setupConfirmPassword}
                  required
                  error={fieldErrors.confirmPassword}
                >
                  <input
                    type={showPassword ? "text" : "password"}
                    required
                    minLength={8}
                    maxLength={100}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>
            </section>

            <div className="flex justify-end border-t border-slate-100 pt-5">
              <button
                type="submit"
                disabled={submitting}
                className="inline-flex items-center justify-center rounded-xl bg-indigo-600 px-6 py-2.5 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 disabled:opacity-60"
              >
                {submitting ? t.desktop.setupCreating : t.desktop.setupSubmit}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
}
