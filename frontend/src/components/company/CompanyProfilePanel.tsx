"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { Edit2, ImageUp, RotateCcw, Trash2 } from "lucide-react";
import { AddressFields } from "@/components/ui/AddressFields";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { companyApi, settingsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { isValidCompanyLogoFile, isValidHexColor } from "@/lib/file-validation";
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
import type {
  AddressDto,
  CompanyResponse,
  CompanySettingsResponse,
} from "@/types/api";

const EMPTY_ADDRESS: AddressDto = {
  postalCode: "",
  street: "",
  number: "",
  complement: "",
  neighborhood: "",
  city: "",
  state: "",
};

const DEFAULT_BRAND_COLORS = {
  primary: "#312E81",
  secondary: "#4338CA",
  accent: "#4F46E5",
};

const BRAND_PRESETS = [
  { name: "Indigo", primary: "#312E81", secondary: "#4338CA", accent: "#4F46E5" },
  { name: "Esmeralda", primary: "#065F46", secondary: "#047857", accent: "#10B981" },
  { name: "Oceano", primary: "#0F172A", secondary: "#1E3A8A", accent: "#0284C7" },
  { name: "Bordo", primary: "#7F1D1D", secondary: "#991B1B", accent: "#D97706" },
  { name: "Petróleo", primary: "#134E4A", secondary: "#0F766E", accent: "#06B6D4" },
];

const CHECKERBOARD_STYLE: React.CSSProperties = {
  backgroundImage:
    "linear-gradient(45deg, #f1f5f9 25%, transparent 25%), linear-gradient(-45deg, #f1f5f9 25%, transparent 25%), linear-gradient(45deg, transparent 75%, #f1f5f9 75%), linear-gradient(-45deg, transparent 75%, #f1f5f9 75%)",
  backgroundSize: "16px 16px",
  backgroundPosition: "0 0, 0 8px, 8px -8px, -8px 0px",
};

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace("#", "");
  return [
    parseInt(clean.slice(0, 2), 16),
    parseInt(clean.slice(2, 4), 16),
    parseInt(clean.slice(4, 6), 16),
  ];
}

function getContrastingTextColor(hex: string): string {
  if (!isValidHexColor(hex)) return "#FFFFFF";
  const [r, g, b] = hexToRgb(hex);
  const toLinear = (v: number) => {
    const c = v / 255;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  };
  const lum = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
  return lum > 0.35 ? "#0F172A" : "#FFFFFF";
}

function blendWithWhite(hex: string, ratio: number): string {
  if (!isValidHexColor(hex)) return "#EEF2FF";
  const [r, g, b] = hexToRgb(hex);
  const mix = (c: number) => Math.round(255 * (1 - ratio) + c * ratio);
  return `rgb(${mix(r)}, ${mix(g)}, ${mix(b)})`;
}

async function fileHasTransparentPixels(file: File): Promise<boolean> {
  if (typeof document === "undefined") return true;
  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const element = new window.Image();
      element.onload = () => resolve(element);
      element.onerror = () => reject(new Error("Invalid image"));
      element.src = objectUrl;
    });
    const canvas = document.createElement("canvas");
    canvas.width = img.naturalWidth || img.width;
    canvas.height = img.naturalHeight || img.height;
    if (canvas.width <= 0 || canvas.height <= 0) return false;
    const ctx = canvas.getContext("2d");
    if (!ctx) return true;
    ctx.drawImage(img, 0, 0);
    const data = ctx.getImageData(0, 0, canvas.width, canvas.height).data;
    for (let i = 3; i < data.length; i += 4) {
      if (data[i] < 255) {
        return true;
      }
    }
    return false;
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

export interface CompanyProfilePanelProps {
  mode?: "full" | "profile" | "branding";
  company?: CompanyResponse | null;
  settings?: CompanySettingsResponse | null;
  onCompanyUpdated?: (next: CompanyResponse) => void;
  onSettingsUpdated?: (next: CompanySettingsResponse) => void;
}

export function CompanyProfilePanel({
  mode = "full",
  company: externalCompany,
  settings: externalSettings,
  onCompanyUpdated,
  onSettingsUpdated,
}: CompanyProfilePanelProps) {
  const { locale, t } = useLocale();
  const toast = useToast();
  const { setCompanyProfile, refreshCompanyBranding } = useAuth();

  const [company, setCompany] = useState<CompanyResponse | null>(externalCompany ?? null);
  const [settings, setSettings] = useState<CompanySettingsResponse | null>(
    externalSettings ?? null
  );
  const [loading, setLoading] = useState(
    externalCompany === undefined && externalSettings === undefined
  );

  // Company Profile form state
  const [editingProfile, setEditingProfile] = useState(false);
  const [profileName, setProfileName] = useState("");
  const [profileCnpj, setProfileCnpj] = useState("");
  const [profileCpf, setProfileCpf] = useState("");
  const [profileCtf, setProfileCtf] = useState("");
  const [profileEmail, setProfileEmail] = useState("");
  const [profilePhone, setProfilePhone] = useState("");
  const [profileAddress, setProfileAddress] = useState<AddressDto>(EMPTY_ADDRESS);
  const [savingProfile, setSavingProfile] = useState(false);
  const [profileErrors, setProfileErrors] = useState<Record<string, string>>({});

  // Branding & Logo state
  const logoInputRef = useRef<HTMLInputElement | null>(null);
  const logoUrlRef = useRef<string | null>(null);
  const [logoPreviewUrl, setLogoPreviewUrl] = useState<string | null>(null);
  const [logoUploading, setLogoUploading] = useState(false);
  const [logoProgress, setLogoProgress] = useState<number>(0);
  const [logoRemoving, setLogoRemoving] = useState(false);
  const [brandPrimary, setBrandPrimary] = useState(DEFAULT_BRAND_COLORS.primary);
  const [brandSecondary, setBrandSecondary] = useState(DEFAULT_BRAND_COLORS.secondary);
  const [brandAccent, setBrandAccent] = useState(DEFAULT_BRAND_COLORS.accent);
  const [savingBranding, setSavingBranding] = useState(false);

  const replaceLogoPreviewUrl = useCallback((nextUrl: string | null) => {
    const prev = logoUrlRef.current;
    if (prev && prev !== nextUrl) {
      URL.revokeObjectURL(prev);
    }
    logoUrlRef.current = nextUrl;
    setLogoPreviewUrl(nextUrl);
  }, []);

  useEffect(() => {
    return () => {
      if (logoUrlRef.current) {
        URL.revokeObjectURL(logoUrlRef.current);
        logoUrlRef.current = null;
      }
    };
  }, []);

  const populateProfileForm = useCallback((comp: CompanyResponse) => {
    setProfileName(comp.name);
    setProfileCnpj(
      comp.cnpj || (onlyDigits(comp.taxIdentifier).length === 14 ? comp.taxIdentifier : "")
    );
    setProfileCpf(
      comp.cpf || (onlyDigits(comp.taxIdentifier).length === 11 ? comp.taxIdentifier : "")
    );
    setProfileCtf(comp.ctfNumber || "");
    setProfileEmail(comp.email);
    setProfilePhone(comp.phone || "");
    setProfileAddress(comp.address || EMPTY_ADDRESS);
  }, []);

  const populateBrandingForm = useCallback((setRes: CompanySettingsResponse) => {
    setBrandPrimary(setRes.brandPrimaryColor || DEFAULT_BRAND_COLORS.primary);
    setBrandSecondary(setRes.brandSecondaryColor || DEFAULT_BRAND_COLORS.secondary);
    setBrandAccent(setRes.brandAccentColor || DEFAULT_BRAND_COLORS.accent);
  }, []);

  const loadLogoPreview = useCallback(
    async (hasLogo?: boolean) => {
      if (!hasLogo) {
        replaceLogoPreviewUrl(null);
        return;
      }
      try {
        const { blob } = await companyApi.fetchLogoBlob();
        replaceLogoPreviewUrl(URL.createObjectURL(blob));
      } catch {
        replaceLogoPreviewUrl(null);
      }
    },
    [replaceLogoPreviewUrl]
  );

  // Sync external props when provided (e.g., from /settings)
  useEffect(() => {
    if (externalCompany !== undefined) {
      setCompany(externalCompany);
      if (externalCompany) {
        populateProfileForm(externalCompany);
      }
    }
  }, [externalCompany, populateProfileForm]);

  useEffect(() => {
    if (externalSettings !== undefined) {
      setSettings(externalSettings);
      if (externalSettings) {
        populateBrandingForm(externalSettings);
        void loadLogoPreview(Boolean(externalSettings.hasLogo));
      } else {
        replaceLogoPreviewUrl(null);
      }
    }
  }, [externalSettings, loadLogoPreview, populateBrandingForm, replaceLogoPreviewUrl]);

  // Self-load when external props are not provided (e.g., dedicated /company-profile page)
  useEffect(() => {
    if (externalCompany !== undefined || externalSettings !== undefined) {
      setLoading(false);
      return;
    }
    let active = true;
    async function load() {
      setLoading(true);
      try {
        const [compRes, setRes] = await Promise.all([companyApi.me(), settingsApi.get()]);
        if (!active) return;
        setCompany(compRes);
        populateProfileForm(compRes);
        setSettings(setRes);
        populateBrandingForm(setRes);
        await loadLogoPreview(Boolean(setRes.hasLogo));
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [
    externalCompany,
    externalSettings,
    loadLogoPreview,
    populateBrandingForm,
    populateProfileForm,
    t.common.unexpectedError,
    toast,
  ]);

  const openProfileEdit = () => {
    if (!company) return;
    populateProfileForm(company);
    setProfileErrors({});
    setEditingProfile(true);
  };

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    const errors: Record<string, string> = {};

    const trimmedName = profileName.trim();
    const trimmedEmail = profileEmail.trim();
    const cnpjDigits = onlyDigits(profileCnpj);
    const cpfDigits = onlyDigits(profileCpf);
    const trimmedCtf = profileCtf.trim();
    const trimmedPhone = profilePhone.trim();
    const trimmedPostalCode = profileAddress.postalCode?.trim() || "";
    const trimmedState = profileAddress.state?.trim() || "";

    if (!trimmedName) {
      errors.name = t.settings.companyNameRequired;
    }
    if (!isValidEmail(trimmedEmail)) {
      errors.email = t.settings.invalidEmail;
    }
    if (!cnpjDigits && !cpfDigits) {
      errors.cnpj = t.settings.atLeastOneTaxIdRequired;
    }
    if (cnpjDigits && !isValidCnpj(profileCnpj)) {
      errors.cnpj = t.settings.invalidCnpj;
    }
    if (cpfDigits && !isValidCpf(profileCpf)) {
      errors.cpf = t.settings.invalidCpf;
    }
    if (trimmedCtf && !isValidCtfNumber(trimmedCtf)) {
      errors.ctfNumber = t.settings.ctfInvalid;
    }
    if (trimmedPhone && !isValidPhone(trimmedPhone)) {
      errors.phone = t.settings.invalidPhone;
    }
    if (trimmedPostalCode && !isValidPostalCode(trimmedPostalCode)) {
      errors["address.postalCode"] = t.settings.invalidPostalCode;
    }
    if (trimmedState && !isValidStateCode(trimmedState)) {
      errors["address.state"] = t.settings.invalidState;
    }

    if (Object.keys(errors).length > 0) {
      setProfileErrors(errors);
      toast.error(Object.values(errors)[0]);
      return;
    }

    setProfileErrors({});
    setSavingProfile(true);
    try {
      const updated = await companyApi.updateMe({
        taxIdentifier: null,
        cnpj: cnpjDigits || null,
        cpf: cpfDigits || null,
        ctfNumber: trimmedCtf || null,
        name: trimmedName,
        email: trimmedEmail,
        phone: trimmedPhone || null,
        address: cleanAddressDto(profileAddress),
      });
      setCompany(updated);
      setCompanyProfile(updated);
      onCompanyUpdated?.(updated);
      setEditingProfile(false);
      toast.success(t.settings.profileSavedToast);
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setProfileErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSelectLogo = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;

    const validation = isValidCompanyLogoFile(file);
    if (validation === "invalid_type") {
      toast.error(t.settings.branding.logoInvalidType);
      return;
    }
    if (validation === "too_large") {
      toast.error(t.settings.branding.logoTooLarge);
      return;
    }

    try {
      const transparent = await fileHasTransparentPixels(file);
      if (!transparent) {
        toast.error(t.settings.branding.logoMustBeTransparent);
        return;
      }
    } catch {
      toast.error(t.settings.branding.logoInvalidType);
      return;
    }

    setLogoUploading(true);
    setLogoProgress(0);
    try {
      const updated = await companyApi.uploadLogo(file, setLogoProgress);
      setSettings(updated);
      onSettingsUpdated?.(updated);
      await loadLogoPreview(true);
      await refreshCompanyBranding();
      toast.success(t.settings.branding.logoUploadedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLogoUploading(false);
      setLogoProgress(0);
    }
  };

  const handleDeleteLogo = async () => {
    setLogoRemoving(true);
    try {
      const updated = await companyApi.deleteLogo();
      setSettings(updated);
      onSettingsUpdated?.(updated);
      await loadLogoPreview(false);
      await refreshCompanyBranding();
      toast.success(t.settings.branding.logoDeletedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLogoRemoving(false);
    }
  };

  const handleSaveBranding = async (e: React.FormEvent) => {
    e.preventDefault();
    if (
      !isValidHexColor(brandPrimary) ||
      !isValidHexColor(brandSecondary) ||
      !isValidHexColor(brandAccent)
    ) {
      toast.error(t.settings.branding.invalidHexColor);
      return;
    }

    setSavingBranding(true);
    try {
      const updated = await companyApi.updateBranding({
        brandPrimaryColor: brandPrimary.trim().toUpperCase(),
        brandSecondaryColor: brandSecondary.trim().toUpperCase(),
        brandAccentColor: brandAccent.trim().toUpperCase(),
      });
      setSettings(updated);
      onSettingsUpdated?.(updated);
      populateBrandingForm(updated);
      await refreshCompanyBranding();
      toast.success(t.settings.branding.brandingSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingBranding(false);
    }
  };

  const handleResetBrandingColors = async () => {
    setSavingBranding(true);
    try {
      const updated = await companyApi.updateBranding({
        brandPrimaryColor: null,
        brandSecondaryColor: null,
        brandAccentColor: null,
      });
      setSettings(updated);
      onSettingsUpdated?.(updated);
      setBrandPrimary(DEFAULT_BRAND_COLORS.primary);
      setBrandSecondary(DEFAULT_BRAND_COLORS.secondary);
      setBrandAccent(DEFAULT_BRAND_COLORS.accent);
      await refreshCompanyBranding();
      toast.success(t.settings.branding.brandingResetToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingBranding(false);
    }
  };

  if (loading) {
    return <LoadingSkeleton rows={5} />;
  }

  const showProfile = mode === "full" || mode === "profile";
  const showBranding = mode === "full" || mode === "branding";

  const safePrimary = isValidHexColor(brandPrimary)
    ? brandPrimary
    : DEFAULT_BRAND_COLORS.primary;
  const safeSecondary = isValidHexColor(brandSecondary)
    ? brandSecondary
    : DEFAULT_BRAND_COLORS.secondary;
  const safeAccent = isValidHexColor(brandAccent) ? brandAccent : DEFAULT_BRAND_COLORS.accent;
  const onPrimary = getContrastingTextColor(safePrimary);
  const tableHeaderBg = blendWithWhite(safePrimary, 0.1);
  const borderTint = blendWithWhite(safeSecondary, 0.3);

  const previewContactLine = company
    ? [company.email, company.phone ? formatPhone(company.phone) : null]
        .filter((v): v is string => Boolean(v && v !== "—"))
        .join(" · ")
    : "";
  const previewAddressLine =
    company?.address && formatAddressLine(company.address) !== "—"
      ? formatAddressLine(company.address)
      : "";

  return (
    <div className="space-y-6">
      {showProfile && company && (
        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
            <div className="flex items-center gap-4">
              <div
                className="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-xl border border-slate-200 p-1.5"
                style={logoPreviewUrl ? CHECKERBOARD_STYLE : { backgroundColor: safePrimary }}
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
                    style={{ color: onPrimary }}
                  >
                    {company.name.slice(0, 2).toUpperCase()}
                  </span>
                )}
              </div>
              <div>
                <h2 className="text-lg font-bold text-slate-900">{company.name}</h2>
                {formatCompanyPdfIdentificationLine(company) && (
                  <p className="tabular-nums text-sm text-slate-500">
                    {formatCompanyPdfIdentificationLine(company)}
                  </p>
                )}
                {mode === "full" && (
                  <div className="mt-1.5 flex items-center gap-2">
                    <span className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                      {t.settings.brandingSummary}:
                    </span>
                    <div className="flex items-center gap-1">
                      {[safePrimary, safeSecondary, safeAccent].map((color, idx) => (
                        <span
                          key={`${color}-${idx}`}
                          title={color}
                          className="h-3.5 w-3.5 rounded-full border border-slate-200"
                          style={{ backgroundColor: color }}
                        />
                      ))}
                    </div>
                  </div>
                )}
              </div>
            </div>
            <div className="flex items-center gap-2.5">
              <EnumBadge category="companyStatus" value={company.status} />
              {!editingProfile && (
                <button
                  type="button"
                  onClick={openProfileEdit}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <Edit2 className="h-3.5 w-3.5" />
                  <span>{t.settings.editProfile}</span>
                </button>
              )}
            </div>
          </div>

          {editingProfile ? (
            <form onSubmit={(e) => void handleSaveProfile(e)} noValidate className="space-y-4">
              <div className="rounded-xl border border-indigo-100 bg-indigo-50/50 px-3.5 py-2.5 text-xs text-indigo-800">
                {t.settings.identificationHint}
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField label={t.settings.companyName} required error={profileErrors.name}>
                  <input
                    type="text"
                    required
                    maxLength={150}
                    value={profileName}
                    onChange={(e) => setProfileName(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField label={t.settings.companyEmail} required error={profileErrors.email}>
                  <input
                    type="email"
                    required
                    maxLength={150}
                    value={profileEmail}
                    onChange={(e) => setProfileEmail(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.settings.cnpj}
                  error={profileErrors.cnpj || profileErrors.taxIdentifier}
                >
                  <input
                    type="text"
                    maxLength={18}
                    placeholder="00.000.000/0000-00"
                    value={profileCnpj}
                    onChange={(e) => setProfileCnpj(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField label={t.settings.cpf} error={profileErrors.cpf}>
                  <input
                    type="text"
                    maxLength={14}
                    placeholder="000.000.000-00"
                    value={profileCpf}
                    onChange={(e) => setProfileCpf(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.settings.ctfNumber}
                  hint={t.settings.ctfHint}
                  error={profileErrors.ctfNumber}
                >
                  <input
                    type="text"
                    maxLength={30}
                    placeholder={t.settings.ctfPlaceholder}
                    value={profileCtf}
                    onChange={(e) => setProfileCtf(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.settings.phone}
                  hint={t.common.optional}
                  error={profileErrors.phone}
                >
                  <input
                    type="text"
                    maxLength={20}
                    placeholder={t.settings.phonePlaceholder}
                    value={profilePhone}
                    onChange={(e) => setProfilePhone(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>

              <AddressFields
                value={profileAddress}
                onChange={setProfileAddress}
                fieldErrors={profileErrors}
              />

              <div className="flex flex-wrap items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => {
                    setEditingProfile(false);
                    setProfileErrors({});
                  }}
                  disabled={savingProfile}
                  className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  {t.settings.cancelEdit}
                </button>
                <button
                  type="submit"
                  disabled={savingProfile}
                  className="rounded-xl bg-indigo-600 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  {savingProfile ? t.common.saving : t.settings.saveProfile}
                </button>
              </div>
            </form>
          ) : (
            <dl className="grid grid-cols-1 gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
              <div>
                <dt className="text-xs font-semibold uppercase text-slate-400">
                  {t.settings.cnpj}
                </dt>
                <dd className="mt-1 tabular-nums font-medium text-slate-800">
                  {company.cnpj
                    ? formatCnpj(company.cnpj)
                    : onlyDigits(company.taxIdentifier).length === 14
                      ? formatCnpj(company.taxIdentifier)
                      : t.settings.notRegistered}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-semibold uppercase text-slate-400">
                  {t.settings.cpf}
                </dt>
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
                <dt className="text-xs font-semibold uppercase text-slate-400">
                  {t.settings.phone}
                </dt>
                <dd className="mt-1 font-medium text-slate-800">
                  {formatPhone(company.phone)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-semibold uppercase text-slate-400">
                  {t.settings.accountEmail}
                </dt>
                <dd className="mt-1 font-medium text-slate-800">{company.accountEmail}</dd>
              </div>
              <div className="sm:col-span-2">
                <dt className="text-xs font-semibold uppercase text-slate-400">
                  {t.customers.address}
                </dt>
                <dd className="mt-1 font-medium text-slate-800">
                  {formatAddressLine(company.address)}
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
        </div>
      )}

      {showBranding && settings && (
        <div className="space-y-6">
          {mode === "full" && (
            <div>
              <h2 className="text-base font-bold text-slate-900">
                {t.settings.brandingSectionTitle}
              </h2>
              <p className="mt-0.5 text-xs text-slate-500">{t.settings.branding.subtitle}</p>
            </div>
          )}

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            {/* Logo Card */}
            <div className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
              <div>
                <h3 className="text-base font-bold text-slate-900">
                  {t.settings.branding.logoTitle}
                </h3>
                <p className="mt-1 text-xs text-slate-500">{t.settings.branding.logoHint}</p>
              </div>

              <div
                className="flex min-h-[140px] items-center justify-center rounded-xl border border-dashed border-slate-300 p-4"
                style={CHECKERBOARD_STYLE}
              >
                {logoPreviewUrl ? (
                  /* eslint-disable-next-line @next/next/no-img-element */
                  <img
                    src={logoPreviewUrl}
                    alt={company?.name || "Company Logo"}
                    className="max-h-24 max-w-full object-contain"
                  />
                ) : (
                  <p className="max-w-xs text-center text-xs text-slate-500">
                    {t.settings.branding.noLogoYet}
                  </p>
                )}
              </div>

              {logoUploading && (
                <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                  <div
                    className="h-full bg-indigo-600 transition-all"
                    style={{ width: `${Math.max(15, logoProgress)}%` }}
                  />
                </div>
              )}

              <input
                ref={logoInputRef}
                type="file"
                accept="image/png,.png"
                onChange={(e) => void handleSelectLogo(e)}
                className="hidden"
              />

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => logoInputRef.current?.click()}
                  disabled={logoUploading || logoRemoving}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  <ImageUp className="h-4 w-4" />
                  <span>
                    {logoUploading
                      ? `${t.common.loading} ${logoProgress > 0 ? `${logoProgress}%` : ""}`
                      : settings.hasLogo
                        ? t.settings.branding.replaceLogo
                        : t.settings.branding.selectLogo}
                  </span>
                </button>
                {settings.hasLogo && (
                  <button
                    type="button"
                    onClick={() => void handleDeleteLogo()}
                    disabled={logoUploading || logoRemoving}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100 disabled:opacity-50"
                  >
                    <Trash2 className="h-4 w-4" />
                    <span>{t.settings.branding.removeLogo}</span>
                  </button>
                )}
              </div>
            </div>

            {/* Color Palette Card */}
            <form
              onSubmit={(e) => void handleSaveBranding(e)}
              className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs"
            >
              <div>
                <h3 className="text-base font-bold text-slate-900">
                  {t.settings.branding.colorsTitle}
                </h3>
                <p className="mt-1 text-xs text-slate-500">{t.settings.branding.colorsHint}</p>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                {[
                  {
                    label: t.settings.branding.primaryColor,
                    value: brandPrimary,
                    setter: setBrandPrimary,
                  },
                  {
                    label: t.settings.branding.secondaryColor,
                    value: brandSecondary,
                    setter: setBrandSecondary,
                  },
                  {
                    label: t.settings.branding.accentColor,
                    value: brandAccent,
                    setter: setBrandAccent,
                  },
                ].map((item) => (
                  <div key={item.label} className="space-y-1.5">
                    <label className="block text-xs font-semibold text-slate-700">
                      {item.label}
                    </label>
                    <div className="flex items-center gap-2">
                      <input
                        type="color"
                        value={
                          isValidHexColor(item.value)
                            ? item.value
                            : DEFAULT_BRAND_COLORS.primary
                        }
                        onChange={(e) => item.setter(e.target.value.toUpperCase())}
                        className="h-9 w-11 cursor-pointer rounded-lg border border-slate-300 bg-white p-0.5"
                      />
                      <input
                        type="text"
                        maxLength={7}
                        value={item.value}
                        onChange={(e) => item.setter(e.target.value)}
                        className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 font-mono text-xs uppercase text-slate-800"
                      />
                    </div>
                  </div>
                ))}
              </div>

              <div>
                <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  {t.settings.branding.presetsLabel}
                </p>
                <div className="flex flex-wrap gap-2">
                  {BRAND_PRESETS.map((preset) => (
                    <button
                      key={preset.name}
                      type="button"
                      onClick={() => {
                        setBrandPrimary(preset.primary);
                        setBrandSecondary(preset.secondary);
                        setBrandAccent(preset.accent);
                      }}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <span
                        className="h-3 w-3 rounded-full"
                        style={{ backgroundColor: preset.primary }}
                      />
                      <span
                        className="h-3 w-3 rounded-full"
                        style={{ backgroundColor: preset.accent }}
                      />
                      <span>{preset.name}</span>
                    </button>
                  ))}
                </div>
              </div>

              <div className="flex flex-wrap items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => void handleResetBrandingColors()}
                  disabled={savingBranding}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <RotateCcw className="h-4 w-4" />
                  <span>{t.settings.branding.resetDefaults}</span>
                </button>
                <button
                  type="submit"
                  disabled={savingBranding}
                  className="rounded-xl bg-indigo-600 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  {savingBranding ? t.common.saving : t.settings.branding.saveBranding}
                </button>
              </div>
            </form>
          </div>

          {/* Live PDF Header & Table Preview */}
          <div className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <h3 className="text-base font-bold text-slate-900">
              {t.settings.branding.previewTitle}
            </h3>
            <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xs">
              <div
                className="flex flex-col justify-between gap-4 p-4 sm:flex-row sm:items-center"
                style={{
                  backgroundColor: safePrimary,
                  color: onPrimary,
                  borderBottom: `3px solid ${safeAccent}`,
                }}
              >
                <div className="flex items-center gap-3.5">
                  {logoPreviewUrl && (
                    /* eslint-disable-next-line @next/next/no-img-element */
                    <img
                      src={logoPreviewUrl}
                      alt={company?.name || "Logo preview"}
                      className="h-12 max-w-[96px] object-contain"
                    />
                  )}
                  <div className="space-y-0.5">
                    <p className="text-sm font-bold">
                      {company?.name || "Empresa Modelo Ltda"}
                    </p>
                    {(company
                      ? formatCompanyPdfIdentificationLine(company)
                      : "CNPJ: 11.222.333/0001-81") && (
                      <p className="text-xs opacity-85">
                        {company
                          ? formatCompanyPdfIdentificationLine(company)
                          : "CNPJ: 11.222.333/0001-81"}
                      </p>
                    )}
                    {previewContactLine && (
                      <p className="text-[11px] opacity-80">{previewContactLine}</p>
                    )}
                    {previewAddressLine && (
                      <p className="text-[11px] opacity-80">{previewAddressLine}</p>
                    )}
                  </div>
                </div>
                <div className="sm:text-right">
                  <p className="text-sm font-bold">
                    {t.settings.branding.previewReportTitle}
                  </p>
                  <p className="text-xs opacity-80">#001</p>
                </div>
              </div>

              <div className="space-y-3 p-4">
                <p
                  className="text-xs font-bold uppercase tracking-wider"
                  style={{
                    color: onPrimary === "#0F172A" ? "#334155" : safePrimary,
                  }}
                >
                  {t.settings.branding.previewSection}
                </p>
                <div
                  className="overflow-hidden rounded-lg border"
                  style={{ borderColor: borderTint }}
                >
                  <div
                    className="grid grid-cols-3 px-3 py-2 text-xs font-bold"
                    style={{
                      backgroundColor: tableHeaderBg,
                      color: onPrimary === "#0F172A" ? "#334155" : safePrimary,
                    }}
                  >
                    <span>{t.settings.branding.previewColItem}</span>
                    <span>{t.settings.branding.previewColStatus}</span>
                    <span className="text-right">{t.settings.branding.previewColAmount}</span>
                  </div>
                  <div className="grid grid-cols-3 border-t border-slate-100 px-3 py-2 text-xs text-slate-700">
                    <span>#001 — 1/2</span>
                    <span
                      className="font-semibold"
                      style={{
                        color:
                          getContrastingTextColor(safeAccent) === "#0F172A"
                            ? "#334155"
                            : safeAccent,
                      }}
                    >
                      Parcial
                    </span>
                    <span className="text-right font-semibold text-slate-900">
                      R$ 500,00
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
