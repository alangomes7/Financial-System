"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams, type ReadonlyURLSearchParams } from "next/navigation";
import { Building2, CheckCircle2, Edit2, KeyRound, Plus, Power, PowerOff } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { AddressFields } from "@/components/ui/AddressFields";
import { adminCompaniesApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  cleanAddressDto,
  formatCompanyPdfIdentificationLine,
  formatDateTime,
  formatPhone,
  isValidCtfNumber,
  onlyDigits,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { AddressDto, CompanyResponse, CompanyStatus } from "@/types/api";

const EMPTY_ADDRESS: AddressDto = {
  postalCode: "",
  street: "",
  number: "",
  complement: "",
  neighborhood: "",
  city: "",
  state: "",
};

const STATUS_OPTIONS: Array<CompanyStatus | ""> = ["", "ACTIVE", "INACTIVE"];

function AdminCompaniesContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as CompanyStatus | null) || "";

  const [companies, setCompanies] = useState<CompanyResponse[]>([]);
  const requestKey = statusParam;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;

  const [modalOpen, setModalOpen] = useState(false);
  const [dismissedParams, setDismissedParams] = useState<ReadonlyURLSearchParams | null>(null);
  const [editing, setEditing] = useState<CompanyResponse | null>(null);
  const [cnpj, setCnpj] = useState("");
  const [cpf, setCpf] = useState("");
  const [ctfNumber, setCtfNumber] = useState("");
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [address, setAddress] = useState<AddressDto>(EMPTY_ADDRESS);
  const [accountEmail, setAccountEmail] = useState("");
  const [accountPassword, setAccountPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const [toggleTarget, setToggleTarget] = useState<{
    company: CompanyResponse;
    action: "activate" | "deactivate";
  } | null>(null);
  const [toggling, setToggling] = useState(false);

  const [credentialsTarget, setCredentialsTarget] = useState<CompanyResponse | null>(null);
  const [resetEmail, setResetEmail] = useState("");
  const [resetPassword, setResetPassword] = useState("");
  const [resetConfirmPassword, setResetConfirmPassword] = useState("");
  const [resettingCredentials, setResettingCredentials] = useState(false);
  const [resetFieldErrors, setResetFieldErrors] = useState<Record<string, string>>({});

  const isUrlCreateOpen =
    searchParams.get("action") === "new" && dismissedParams !== searchParams;
  const isModalOpen = modalOpen || isUrlCreateOpen;

  const fetchCompanies = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const res = await adminCompaniesApi.list(statusParam || undefined);
        if (!isActive()) return;
        setCompanies(res);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [requestKey, statusParam, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const res = await adminCompaniesApi.list(statusParam || undefined);
        if (!active) return;
        setCompanies(res);
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoadedKey(requestKey);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [requestKey, statusParam, toast, t.common.unexpectedError]);

  const loadCompanies = useCallback(async () => {
    setReloading(true);
    try {
      await fetchCompanies();
    } finally {
      setReloading(false);
    }
  }, [fetchCompanies]);

  const resetFormFields = () => {
    setEditing(null);
    setCnpj("");
    setCpf("");
    setCtfNumber("");
    setName("");
    setEmail("");
    setPhone("");
    setAddress(EMPTY_ADDRESS);
    setAccountEmail("");
    setAccountPassword("");
    setFieldErrors({});
  };

  const openCreateModal = () => {
    resetFormFields();
    setModalOpen(true);
  };

  const openEditModal = (c: CompanyResponse) => {
    setEditing(c);
    setCnpj(c.cnpj || (onlyDigits(c.taxIdentifier).length === 14 ? c.taxIdentifier : ""));
    setCpf(c.cpf || (onlyDigits(c.taxIdentifier).length === 11 ? c.taxIdentifier : ""));
    setCtfNumber(c.ctfNumber || "");
    setName(c.name);
    setEmail(c.email);
    setPhone(c.phone || "");
    setAddress(c.address || EMPTY_ADDRESS);
    setFieldErrors({});
    setModalOpen(true);
  };

  const closeModal = () => {
    setModalOpen(false);
    setDismissedParams(searchParams);
    resetFormFields();
    if (searchParams.get("action") === "new") {
      router.replace("/admin/companies");
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setFieldErrors({});

    const cnpjDigits = onlyDigits(cnpj);
    const cpfDigits = onlyDigits(cpf);
    const trimmedCtf = ctfNumber.trim();
    if (!cnpjDigits && !cpfDigits) {
      toast.error(t.settings.atLeastOneTaxIdRequired);
      setFieldErrors({ cnpj: t.settings.atLeastOneTaxIdRequired });
      return;
    }
    if (trimmedCtf && !isValidCtfNumber(trimmedCtf)) {
      toast.error(t.settings.ctfInvalid);
      setFieldErrors({ ctfNumber: t.settings.ctfInvalid });
      return;
    }

    setSubmitting(true);
    try {
      if (editing) {
        await adminCompaniesApi.update(editing.id, {
          taxIdentifier: cnpjDigits || cpfDigits,
          cnpj: cnpjDigits || null,
          cpf: cpfDigits || null,
          ctfNumber: trimmedCtf || null,
          name: name.trim(),
          email: email.trim(),
          phone: phone.trim() || null,
          address: cleanAddressDto(address),
        });
        toast.success(t.admin.companyUpdatedToast);
      } else {
        await adminCompaniesApi.create({
          taxIdentifier: cnpjDigits || cpfDigits,
          cnpj: cnpjDigits || null,
          cpf: cpfDigits || null,
          ctfNumber: trimmedCtf || null,
          name: name.trim(),
          email: email.trim(),
          phone: phone.trim() || null,
          address: cleanAddressDto(address),
          accountEmail: accountEmail.trim(),
          accountPassword,
        });
        toast.success(t.admin.companyCreatedToast);
      }
      closeModal();
      await loadCompanies();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleToggleStatus = async () => {
    if (!toggleTarget) return;
    setToggling(true);
    try {
      if (toggleTarget.action === "activate") {
        await adminCompaniesApi.activate(toggleTarget.company.id);
        toast.success(t.admin.companyActivatedToast);
      } else {
        await adminCompaniesApi.deactivate(toggleTarget.company.id);
        toast.success(t.admin.companyDeactivatedToast);
      }
      setToggleTarget(null);
      await loadCompanies();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setToggling(false);
    }
  };

  const openResetCredentialsModal = (c: CompanyResponse) => {
    setCredentialsTarget(c);
    setResetEmail(c.accountEmail);
    setResetPassword("");
    setResetConfirmPassword("");
    setResetFieldErrors({});
  };

  const closeResetCredentialsModal = () => {
    setCredentialsTarget(null);
    setResetPassword("");
    setResetConfirmPassword("");
    setResetFieldErrors({});
  };

  const handleResetCredentials = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!credentialsTarget) return;
    setResetFieldErrors({});

    if (resetPassword.length > 0 && resetPassword.length < 8) {
      setResetFieldErrors({ accountPassword: t.admin.passwordTooShort });
      toast.error(t.admin.passwordTooShort);
      return;
    }

    if (resetPassword !== resetConfirmPassword) {
      setResetFieldErrors({ confirmPassword: t.admin.passwordMismatch });
      toast.error(t.admin.passwordMismatch);
      return;
    }

    setResettingCredentials(true);
    try {
      await adminCompaniesApi.resetCredentials(credentialsTarget.id, {
        accountEmail: resetEmail.trim(),
        accountPassword: resetPassword.length > 0 ? resetPassword : null,
      });
      toast.success(t.admin.credentialsResetToast);
      closeResetCredentialsModal();
      await loadCompanies();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setResetFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setResettingCredentials(false);
    }
  };

  const activeCount = companies.filter((c) => c.status === "ACTIVE").length;
  const inactiveCount = companies.filter((c) => c.status === "INACTIVE").length;

  return (
    <AppShell requiredRole="SYSTEM_ADMIN">
      <PageHeader
        title={t.admin.title}
        subtitle={t.admin.subtitle}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={openCreateModal}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.admin.registerCompany}</span>
            </button>
          </div>
        }
      />

      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
        <KpiCard
          label={t.admin.totalCompanies}
          value={companies.length}
          icon={<Building2 className="h-5 w-5" />}
          accent="indigo"
        />
        <KpiCard
          label={t.admin.activeCompanies}
          value={activeCount}
          icon={<CheckCircle2 className="h-5 w-5" />}
          accent="emerald"
        />
        <KpiCard
          label={t.admin.inactiveCompanies}
          value={inactiveCount}
          icon={<PowerOff className="h-5 w-5" />}
          accent="slate"
        />
      </div>

      <div className="mb-5 flex flex-wrap gap-1.5 rounded-xl border border-slate-200 bg-white p-1 w-fit">
        {STATUS_OPTIONS.map((st) => (
          <button
            key={st || "ALL"}
            type="button"
            onClick={() =>
              router.replace(st ? `/admin/companies?status=${st}` : "/admin/companies")
            }
            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition sm:text-sm ${
              statusParam === st
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            {st ? t.enums.companyStatus[st] : t.common.all}
          </button>
        ))}
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : companies.length === 0 ? (
        <EmptyState
          title={t.common.noData}
          icon={<Building2 className="h-6 w-6" />}
          action={
            <button
              type="button"
              onClick={openCreateModal}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white"
            >
              <Plus className="h-4 w-4" />
              <span>{t.admin.registerCompany}</span>
            </button>
          }
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.settings.companyName}</th>
                    <th className="px-4 py-3.5">{t.settings.taxIdentifier}</th>
                    <th className="px-4 py-3.5">{t.settings.accountEmail}</th>
                    <th className="px-4 py-3.5">{t.settings.phone}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5">{t.settings.lastLoginAt}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {companies.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5">
                        <p className="font-semibold text-slate-900">{c.name}</p>
                        <p className="text-xs text-slate-400">{c.email}</p>
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-slate-600">
                        {formatCompanyPdfIdentificationLine(c) || "—"}
                      </td>
                      <td className="px-4 py-3.5 text-slate-600">{c.accountEmail}</td>
                      <td className="px-4 py-3.5 text-slate-600">{formatPhone(c.phone)}</td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="companyStatus" value={c.status} />
                      </td>
                      <td className="px-4 py-3.5 text-slate-500">
                        {formatDateTime(c.lastLoginAt, locale)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          <button
                            type="button"
                            onClick={() => openResetCredentialsModal(c)}
                            title={t.admin.resetLogin}
                            className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                          >
                            <KeyRound className="h-3.5 w-3.5" />
                            <span>{t.admin.resetLogin}</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => openEditModal(c)}
                            title={t.common.edit}
                            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-900"
                          >
                            <Edit2 className="h-4 w-4" />
                          </button>
                          {c.status === "ACTIVE" ? (
                            <button
                              type="button"
                              onClick={() =>
                                setToggleTarget({ company: c, action: "deactivate" })
                              }
                              className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-100"
                            >
                              <PowerOff className="h-3.5 w-3.5" />
                              <span>{t.admin.deactivate}</span>
                            </button>
                          ) : (
                            <button
                              type="button"
                              onClick={() =>
                                setToggleTarget({ company: c, action: "activate" })
                              }
                              className="inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                            >
                              <Power className="h-3.5 w-3.5" />
                              <span>{t.admin.activate}</span>
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {companies.map((c) => (
              <div
                key={c.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-semibold text-slate-900">{c.name}</p>
                    <p className="tabular-nums text-xs text-slate-500">
                      {formatCompanyPdfIdentificationLine(c) || "—"}
                    </p>
                  </div>
                  <EnumBadge category="companyStatus" value={c.status} />
                </div>
                <p className="mt-2 text-xs text-slate-600">{c.accountEmail}</p>
                <div className="mt-3 flex flex-wrap justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => openResetCredentialsModal(c)}
                    className="rounded-lg border border-indigo-200 bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700"
                  >
                    {t.admin.resetLogin}
                  </button>
                  <button
                    type="button"
                    onClick={() => openEditModal(c)}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700"
                  >
                    {t.common.edit}
                  </button>
                  {c.status === "ACTIVE" ? (
                    <button
                      type="button"
                      onClick={() =>
                        setToggleTarget({ company: c, action: "deactivate" })
                      }
                      className="rounded-lg bg-rose-50 px-3 py-1.5 text-xs font-semibold text-rose-700"
                    >
                      {t.admin.deactivate}
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() =>
                        setToggleTarget({ company: c, action: "activate" })
                      }
                      className="rounded-lg bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-700"
                    >
                      {t.admin.activate}
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      {/* Create / Edit Company Modal */}
      <Modal
        open={isModalOpen}
        onClose={closeModal}
        title={editing ? t.admin.editCompany : t.admin.registerCompany}
        size="lg"
        footer={
          <>
            <button
              type="button"
              onClick={closeModal}
              disabled={submitting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="company-form"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="company-form" onSubmit={handleSave} className="space-y-4">
          <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
            {t.settings.identificationHint}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.settings.companyName} error={fieldErrors.name} required>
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
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.settings.cnpj} error={fieldErrors.cnpj || fieldErrors.taxIdentifier}>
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
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.settings.companyEmail} error={fieldErrors.email} required>
              <input
                type="email"
                required
                maxLength={150}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className={inputClassName}
              />
            </FormField>
            <FormField
              label={t.settings.phone}
              error={fieldErrors.phone}
              hint={t.common.optional}
            >
              <input
                type="text"
                maxLength={20}
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                className={inputClassName}
              />
            </FormField>
          </div>

          <AddressFields
            value={address}
            onChange={setAddress}
            fieldErrors={fieldErrors}
          />

          {editing && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-indigo-200 bg-indigo-50/50 p-3.5">
              <div className="min-w-0">
                <p className="text-xs font-bold uppercase tracking-wider text-indigo-700">
                  {t.admin.accountCredentials}
                </p>
                <p className="mt-0.5 truncate text-xs text-slate-600">
                  {t.admin.accountEmail}: <strong className="text-slate-900">{editing.accountEmail}</strong>
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  const target = editing;
                  closeModal();
                  openResetCredentialsModal(target);
                }}
                className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
              >
                <KeyRound className="h-3.5 w-3.5" />
                <span>{t.admin.resetLogin}</span>
              </button>
            </div>
          )}

          {!editing && (
            <div className="space-y-3 rounded-xl border border-indigo-200 bg-indigo-50/50 p-3.5">
              <p className="text-xs font-bold uppercase tracking-wider text-indigo-700">
                {t.admin.accountCredentials}
              </p>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <FormField
                  label={t.admin.accountEmail}
                  error={fieldErrors.accountEmail}
                  required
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
                <FormField
                  label={t.admin.accountPassword}
                  error={fieldErrors.accountPassword}
                  required
                >
                  <input
                    type="password"
                    required
                    minLength={8}
                    maxLength={100}
                    value={accountPassword}
                    onChange={(e) => setAccountPassword(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>
            </div>
          )}
        </form>
      </Modal>

      {/* Reset Company Login Credentials Modal */}
      <Modal
        open={Boolean(credentialsTarget)}
        onClose={closeResetCredentialsModal}
        title={t.admin.resetLoginTitle}
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={closeResetCredentialsModal}
              disabled={resettingCredentials}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="reset-credentials-form"
              disabled={resettingCredentials}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {resettingCredentials ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="reset-credentials-form" onSubmit={handleResetCredentials} className="space-y-4">
          <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
            <p className="font-semibold text-slate-800">{credentialsTarget?.name}</p>
            <p className="mt-0.5">{t.admin.resetLoginSubtitle}</p>
          </div>

          <FormField
            label={t.admin.accountEmail}
            error={resetFieldErrors.accountEmail}
            required
          >
            <input
              type="email"
              required
              maxLength={150}
              value={resetEmail}
              onChange={(e) => setResetEmail(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <FormField
            label={t.admin.newAccountPassword}
            hint={t.admin.newAccountPasswordHint}
            error={resetFieldErrors.accountPassword}
          >
            <input
              type="password"
              minLength={8}
              maxLength={100}
              autoComplete="new-password"
              value={resetPassword}
              onChange={(e) => setResetPassword(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <FormField
            label={t.admin.confirmNewPassword}
            error={resetFieldErrors.confirmPassword}
          >
            <input
              type="password"
              minLength={8}
              maxLength={100}
              autoComplete="new-password"
              value={resetConfirmPassword}
              onChange={(e) => setResetConfirmPassword(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(toggleTarget)}
        onClose={() => setToggleTarget(null)}
        onConfirm={handleToggleStatus}
        title={
          toggleTarget?.action === "activate"
            ? t.admin.activateTitle
            : t.admin.deactivateTitle
        }
        message={
          toggleTarget?.action === "activate"
            ? t.admin.activateMessage
            : t.admin.deactivateMessage
        }
        confirmLabel={
          toggleTarget?.action === "activate" ? t.admin.activate : t.admin.deactivate
        }
        variant={toggleTarget?.action === "activate" ? "primary" : "danger"}
        loading={toggling}
      />
    </AppShell>
  );
}

export default function AdminCompaniesPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <AdminCompaniesContent />
    </Suspense>
  );
}
