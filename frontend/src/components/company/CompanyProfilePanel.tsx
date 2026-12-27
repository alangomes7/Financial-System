"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { PdfDocumentEditor } from "@/components/pdf-editor/PdfDocumentEditor";
import { companyApi, settingsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { isValidHexColor } from "@/lib/file-validation";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CompanyResponse, CompanySettingsResponse } from "@/types/api";
import { CompanyInformationForm } from "./CompanyInformationForm";
import { CompanyLogoUploader } from "./CompanyLogoUploader";
import { OwnCredentialsSectionCard } from "@/components/auth/UpdateOwnCredentialsModal";

const DEFAULT_PRIMARY_COLOR = "#312E81";

function getContrastingTextColor(hex: string): string {
  if (!isValidHexColor(hex)) return "#FFFFFF";
  const clean = hex.replace("#", "");
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  const toLinear = (v: number) => {
    const c = v / 255;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  };
  const lum = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
  return lum > 0.35 ? "#0F172A" : "#FFFFFF";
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
  const { t } = useLocale();
  const toast = useToast();
  const { setCompanyProfile, refreshCompanyBranding } = useAuth();

  const isExternallyControlled =
    externalCompany !== undefined || externalSettings !== undefined;
  const [internalCompany, setInternalCompany] = useState<CompanyResponse | null>(null);
  const [internalSettings, setInternalSettings] = useState<CompanySettingsResponse | null>(null);
  const [internalLoading, setInternalLoading] = useState(!isExternallyControlled);

  const company = externalCompany !== undefined ? externalCompany : internalCompany;
  const settings = externalSettings !== undefined ? externalSettings : internalSettings;
  const loading = !isExternallyControlled && internalLoading;

  const logoUrlRef = useRef<string | null>(null);
  const [logoPreviewUrl, setLogoPreviewUrl] = useState<string | null>(null);
  const effectiveLogoPreviewUrl = settings?.hasLogo ? logoPreviewUrl : null;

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

  useEffect(() => {
    if (externalSettings === undefined || !externalSettings?.hasLogo) {
      return;
    }
    let active = true;
    void companyApi
      .fetchLogoBlob()
      .then(({ blob }) => {
        if (active) {
          replaceLogoPreviewUrl(URL.createObjectURL(blob));
        }
      })
      .catch(() => {
        if (active) {
          replaceLogoPreviewUrl(null);
        }
      });
    return () => {
      active = false;
    };
  }, [externalSettings, replaceLogoPreviewUrl]);

  useEffect(() => {
    if (isExternallyControlled) {
      return;
    }
    let active = true;
    async function load() {
      try {
        const [compRes, setRes] = await Promise.all([companyApi.me(), settingsApi.get()]);
        if (!active) return;
        setInternalCompany(compRes);
        setInternalSettings(setRes);
        if (setRes.hasLogo) {
          await loadLogoPreview(true);
        }
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) setInternalLoading(false);
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [isExternallyControlled, loadLogoPreview, t.common.unexpectedError, toast]);

  if (loading) {
    return <LoadingSkeleton rows={5} />;
  }

  const showProfile = mode === "full" || mode === "profile";
  const showPdfEditor = mode === "branding";

  const safePrimary =
    settings?.brandPrimaryColor && isValidHexColor(settings.brandPrimaryColor)
      ? settings.brandPrimaryColor
      : DEFAULT_PRIMARY_COLOR;
  const onPrimary = getContrastingTextColor(safePrimary);

  return (
    <div className="space-y-6">
      {showProfile && company && (
        <CompanyInformationForm
          company={company}
          logoPreviewUrl={effectiveLogoPreviewUrl}
          primaryColor={safePrimary}
          onPrimaryTextColor={onPrimary}
          onUpdated={(next) => {
            if (externalCompany === undefined) {
              setInternalCompany(next);
            }
            setCompanyProfile(next);
            onCompanyUpdated?.(next);
          }}
        />
      )}

      {mode === "full" && company && (
        <OwnCredentialsSectionCard
          currentEmail={company.accountEmail}
          onEmailUpdated={(nextEmail) => {
            const updatedCompany = { ...company, accountEmail: nextEmail };
            if (externalCompany === undefined) {
              setInternalCompany(updatedCompany);
            }
            setCompanyProfile(updatedCompany);
            onCompanyUpdated?.(updatedCompany);
          }}
        />
      )}

      {showProfile && settings && (
        <div className="max-w-2xl">
          <CompanyLogoUploader
            companyName={company?.name}
            settings={settings}
            logoPreviewUrl={effectiveLogoPreviewUrl}
            onSettingsUpdated={(next) => {
              if (externalSettings === undefined) {
                setInternalSettings(next);
              }
              onSettingsUpdated?.(next);
            }}
            onLogoChanged={async (hasLogo) => {
              await loadLogoPreview(hasLogo);
              await refreshCompanyBranding();
            }}
          />
        </div>
      )}

      {showPdfEditor && settings && (
        <section className="space-y-3">
          <div>
            <h2 className="text-base font-bold text-slate-900">
              {t.settings.branding.editorTitle}
            </h2>
            <p className="mt-0.5 text-xs text-slate-500">
              {t.settings.branding.editorSubtitle}
            </p>
          </div>
          <PdfDocumentEditor
            company={company}
            logoUrl={effectiveLogoPreviewUrl}
            defaultLogoWidthPt={settings.logoWidthPt ?? 72}
            defaultLogoHeightPt={settings.logoHeightPt ?? 50}
          />
        </section>
      )}
    </div>
  );
}
