"use client";

import React, { useCallback, useEffect, useState } from "react";
import { Edit2, KeyRound } from "lucide-react";
import { AddressFields } from "@/components/ui/AddressFields";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { UpdateOwnCredentialsModal } from "@/components/auth/UpdateOwnCredentialsModal";
import { companyApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  cleanAddressDto,
  formatAddressLine,
  formatCnpj,
  formatCompanyPdfIdentificationLine,
  formatCpf,
  formatDateTime,
  formatPhone,
  isValidCnpj,
  isValidCpf,
  isValidCtfNumber,
  isValidEmail,
  isValidPhone,
  isValidPostalCode,
  isValidStateCode,
  onlyDigits,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { AddressDto, CompanyResponse } from "@/types/api";

const EMPTY_ADDRESS: AddressDto = {
  postalCode: "",
  street: "",
  number: "",
  complement: "",
  neighborhood: "",
  city: "",
  state: "",
};

const CHECKERBOARD_STYLE: React.CSSProperties = {
  backgroundImage:
    "linear-gradient(45deg, #f1f5f9 25%, transparent 25%), linear-gradient(-45deg, #f1f5f9 25%, transparent 25%), linear-gradient(45deg, transparent 75%, #f1f5f9 75%), linear-gradient(-45deg, transparent 75%, #f1f5f9 75%)",
  backgroundSize: "16px 16px",
  backgroundPosition: "0 0, 0 8px, 8px -8px, -8px 0px",
};

interface CompanyInformationFormProps {
  company: CompanyResponse;
  logoPreviewUrl: string | null;
  primaryColor: string;
  onPrimaryTextColor: string;
  onUpdated: (next: CompanyResponse) => void;
}

export function CompanyInformationForm({
  company,
  logoPreviewUrl,
  primaryColor,
  onPrimaryTextColor,
  onUpdated,
}: CompanyInformationFormProps) {
  const { locale, t } = useLocale();
  const toast = useToast();

  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [credentialsModalOpen, setCredentialsModalOpen] = useState(false);

  const [name, setName] = useState("");
  const [legalName, setLegalName] = useState("");
  const [cnpj, setCnpj] = useState("");
  const [cpf, setCpf] = useState("");
  const [ctf, setCtf] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [whatsapp, setWhatsapp] = useState("");
  const [website, setWebsite] = useState("");
  const [additionalInfo, setAdditionalInfo] = useState("");
  const [address, setAddress] = useState<AddressDto>(EMPTY_ADDRESS);

  const populate = useCallback((comp: CompanyResponse) => {
    setName(comp.name || "");
    setLegalName(comp.legalName || "");
    setCnpj(comp.cnpj || (onlyDigits(comp.taxIdentifier).length === 14 ? comp.taxIdentifier : ""));
    setCpf(comp.cpf || (onlyDigits(comp.taxIdentifier).length === 11 ? comp.taxIdentifier : ""));
    setCtf(comp.ctfNumber || "");
    setEmail(comp.email || "");
    setPhone(comp.phone || "");
    setWhatsapp(comp.whatsapp || "");
    setWebsite(comp.website || "");
    setAdditionalInfo(comp.additionalInformation || "");
    setAddress(comp.address || EMPTY_ADDRESS);
  }, []);

  useEffect(() => {
    populate(company);
  }, [company, populate]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const nextErrors: Record<string, string> = {};
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();
    const cnpjDigits = onlyDigits(cnpj);
    const cpfDigits = onlyDigits(cpf);
    const trimmedCtf = ctf.trim();
    const trimmedPhone = phone.trim();
    const trimmedWhatsapp = whatsapp.trim();
    const trimmedPostalCode = address.postalCode?.trim() || "";
    const trimmedState = address.state?.trim() || "";

    if (!trimmedName) nextErrors.name = t.settings.companyNameRequired;
    if (!isValidEmail(trimmedEmail)) nextErrors.email = t.settings.invalidEmail;
    if (!cnpjDigits && !cpfDigits) nextErrors.cnpj = t.settings.atLeastOneTaxIdRequired;
    if (cnpjDigits && !isValidCnpj(cnpj)) nextErrors.cnpj = t.settings.invalidCnpj;
    if (cpfDigits && !isValidCpf(cpf)) nextErrors.cpf = t.settings.invalidCpf;
    if (trimmedCtf && !isValidCtfNumber(trimmedCtf)) nextErrors.ctfNumber = t.settings.ctfInvalid;
    if (trimmedPhone && !isValidPhone(trimmedPhone)) nextErrors.phone = t.settings.invalidPhone;
    if (trimmedWhatsapp && !isValidPhone(trimmedWhatsapp)) {
      nextErrors.whatsapp = t.settings.invalidPhone;
    }
    if (trimmedPostalCode && !isValidPostalCode(trimmedPostalCode)) {
      nextErrors["address.postalCode"] = t.settings.invalidPostalCode;
    }
    if (trimmedState && !isValidStateCode(trimmedState)) {
      nextErrors["address.state"] = t.settings.invalidState;
    }

    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors);
      toast.error(Object.values(nextErrors)[0]);
      return;
    }

    setErrors({});
    setSaving(true);
    try {
      const updated = await companyApi.updateMe({
        taxIdentifier: null,
        cnpj: cnpjDigits || null,
        cpf: cpfDigits || null,
        ctfNumber: trimmedCtf || null,
        name: trimmedName,
        legalName: legalName.trim() || null,
        email: trimmedEmail,
        phone: trimmedPhone || null,
        whatsapp: trimmedWhatsapp || null,
        website: website.trim() || null,
        additionalInformation: additionalInfo.trim() || null,
        address: cleanAddressDto(address),
      });
      onUpdated(updated);
      setEditing(false);
      toast.success(t.settings.profileSavedToast);
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
        <div className="flex items-center gap-4">
          <div
            className="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-xl border border-slate-200 p-1.5"
            style={logoPreviewUrl ? CHECKERBOARD_STYLE : { backgroundColor: primaryColor }}
          >
            {logoPreviewUrl ? (
              /* eslint-disable-next-line @next/next/no-img-element */
              <img
                src={logoPreviewUrl}
                alt={company.name}
                className="max-h-full max-w-full object-contain"
              />
            ) : (
              <span
                className="text-lg font-bold tracking-tight"
                style={{ color: onPrimaryTextColor }}
              >
                {company.name.slice(0, 2).toUpperCase()}
              </span>
            )}
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-900">{company.name}</h2>
            {company.legalName && (
              <p className="text-xs text-slate-500">{company.legalName}</p>
            )}
            {formatCompanyPdfIdentificationLine(company) && (
              <p className="tabular-nums text-sm text-slate-500">
                {formatCompanyPdfIdentificationLine(company)}
              </p>
            )}
          </div>
        </div>
        <div className="flex items-center gap-2.5">
          <EnumBadge category="companyStatus" value={company.status} />
          {!editing && (
            <>
              <button
                type="button"
                onClick={() => setCredentialsModalOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3.5 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
              >
                <KeyRound className="h-3.5 w-3.5" />
                <span>{t.auth.myCredentialsAction}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  populate(company);
                  setErrors({});
                  setEditing(true);
                }}
                className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <Edit2 className="h-3.5 w-3.5" />
                <span>{t.settings.editProfile}</span>
              </button>
            </>
          )}
        </div>
      </div>

      {editing ? (
        <form onSubmit={(e) => void handleSave(e)} noValidate className="space-y-4">
          <div className="rounded-xl border border-indigo-100 bg-indigo-50/50 px-3.5 py-2.5 text-xs text-indigo-800">
            {t.settings.identificationHint}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.settings.companyName} required error={errors.name}>
              <input
                type="text"
                required
                maxLength={150}
                value={name}
                onChange={(e) => setName(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField label="Legal Name / Razão Social">
              <input
                type="text"
                maxLength={150}
                placeholder="Razão social / Legal name"
                value={legalName}
                onChange={(e) => setLegalName(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField
              label={t.settings.cnpj}
              error={errors.cnpj || errors.taxIdentifier}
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

            <FormField label={t.settings.cpf} error={errors.cpf}>
              <input
                type="text"
                maxLength={14}
                placeholder="000.000.000-00"
                value={cpf}
                onChange={(e) => setCpf(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField
              label={t.settings.ctfNumber}
              hint={t.settings.ctfHint}
              error={errors.ctfNumber}
            >
              <input
                type="text"
                maxLength={30}
                placeholder={t.settings.ctfPlaceholder}
                value={ctf}
                onChange={(e) => setCtf(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField label={t.settings.companyEmail} required error={errors.email}>
              <input
                type="email"
                required
                maxLength={150}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField label={t.settings.phone} hint={t.common.optional} error={errors.phone}>
              <input
                type="text"
                maxLength={20}
                placeholder={t.settings.phonePlaceholder}
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField label="WhatsApp" hint={t.common.optional} error={errors.whatsapp}>
              <input
                type="text"
                maxLength={20}
                placeholder="+55 (11) 99999-9999"
                value={whatsapp}
                onChange={(e) => setWhatsapp(e.target.value)}
                className={inputClassName}
              />
            </FormField>

            <FormField label="Website" hint={t.common.optional}>
              <input
                type="text"
                maxLength={255}
                placeholder="https://example.com"
                value={website}
                onChange={(e) => setWebsite(e.target.value)}
                className={inputClassName}
              />
            </FormField>
          </div>

          <FormField label="Additional Information" hint={t.common.optional}>
            <textarea
              rows={2}
              maxLength={2000}
              placeholder="Optional details available inside the PDF Editor via {{company.additional_information}}"
              value={additionalInfo}
              onChange={(e) => setAdditionalInfo(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <AddressFields value={address} onChange={setAddress} fieldErrors={errors} />

          <div className="flex flex-wrap items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => {
                setEditing(false);
                setErrors({});
              }}
              disabled={saving}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.settings.cancelEdit}
            </button>
            <button
              type="submit"
              disabled={saving}
              className="rounded-xl bg-indigo-600 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {saving ? t.common.saving : t.settings.saveProfile}
            </button>
          </div>
        </form>
      ) : (
        <dl className="grid grid-cols-1 gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.settings.companyName}
            </dt>
            <dd className="mt-1 font-medium text-slate-800">{company.name}</dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              Legal Name / Razão Social
            </dt>
            <dd className="mt-1 font-medium text-slate-800">
              {company.legalName || t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">{t.settings.cnpj}</dt>
            <dd className="mt-1 tabular-nums font-medium text-slate-800">
              {company.cnpj
                ? formatCnpj(company.cnpj)
                : onlyDigits(company.taxIdentifier).length === 14
                  ? formatCnpj(company.taxIdentifier)
                  : t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">{t.settings.cpf}</dt>
            <dd className="mt-1 tabular-nums font-medium text-slate-800">
              {company.cpf
                ? formatCpf(company.cpf)
                : !company.cnpj && onlyDigits(company.taxIdentifier).length === 11
                  ? formatCpf(company.taxIdentifier)
                  : t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.settings.ctfNumber}
            </dt>
            <dd className="mt-1 tabular-nums font-medium text-slate-800">
              {company.ctfNumber || t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.settings.companyEmail}
            </dt>
            <dd className="mt-1 font-medium text-slate-800">{company.email}</dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">{t.settings.phone}</dt>
            <dd className="mt-1 font-medium text-slate-800">{formatPhone(company.phone)}</dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">WhatsApp</dt>
            <dd className="mt-1 font-medium text-slate-800">
              {company.whatsapp ? formatPhone(company.whatsapp) : t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">Website</dt>
            <dd className="mt-1 break-all font-medium text-slate-800">
              {company.website || t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.settings.accountEmail}
            </dt>
            <dd className="mt-1 flex flex-wrap items-center gap-2 font-medium text-slate-800">
              <span>{company.accountEmail}</span>
              <button
                type="button"
                onClick={() => setCredentialsModalOpen(true)}
                className="inline-flex items-center gap-1 rounded-md bg-indigo-50 px-2 py-0.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
              >
                <KeyRound className="h-3 w-3" />
                <span>{t.common.edit}</span>
              </button>
            </dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.customers.address}
            </dt>
            <dd className="mt-1 font-medium text-slate-800">
              {formatAddressLine(company.address)}
            </dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-xs font-semibold uppercase text-slate-400">
              Additional Information
            </dt>
            <dd className="mt-1 whitespace-pre-line font-medium text-slate-800">
              {company.additionalInformation || t.settings.notRegistered}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase text-slate-400">
              {t.settings.lastLoginAt}
            </dt>
            <dd className="mt-1 font-medium text-slate-800">
              {formatDateTime(company.lastLoginAt, locale)}
            </dd>
          </div>
        </dl>
      )}
      <UpdateOwnCredentialsModal
        open={credentialsModalOpen}
        onClose={() => setCredentialsModalOpen(false)}
        onSavedEmail={(nextEmail) => {
          onUpdated({ ...company, accountEmail: nextEmail });
        }}
      />
    </div>
  );
}
