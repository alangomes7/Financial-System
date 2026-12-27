"use client";

import React, { useRef, useState } from "react";
import { ImageUp, Link2, Link2Off, Save, Trash2 } from "lucide-react";
import { companyApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { isValidCompanyLogoFile, prepareImageFileForUpload } from "@/lib/file-validation";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CompanySettingsResponse } from "@/types/api";

const CHECKERBOARD_STYLE: React.CSSProperties = {
  backgroundImage:
    "linear-gradient(45deg, #f1f5f9 25%, transparent 25%), linear-gradient(-45deg, #f1f5f9 25%, transparent 25%), linear-gradient(45deg, transparent 75%, #f1f5f9 75%), linear-gradient(-45deg, transparent 75%, #f1f5f9 75%)",
  backgroundSize: "16px 16px",
  backgroundPosition: "0 0, 0 8px, 8px -8px, -8px 0px",
};

interface CompanyLogoUploaderProps {
  companyName?: string;
  settings: CompanySettingsResponse;
  logoPreviewUrl: string | null;
  onSettingsUpdated: (next: CompanySettingsResponse) => void;
  onLogoChanged: (hasLogo: boolean) => Promise<void>;
}

export function CompanyLogoUploader({
  companyName,
  settings,
  logoPreviewUrl,
  onSettingsUpdated,
  onLogoChanged,
}: CompanyLogoUploaderProps) {
  const { t } = useLocale();
  const toast = useToast();
  const logoInputRef = useRef<HTMLInputElement | null>(null);

  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);
  const [removing, setRemoving] = useState(false);
  const [savingDims, setSavingDims] = useState(false);

  const externalWidth = settings.logoWidthPt ?? 76;
  const externalHeight = settings.logoHeightPt ?? 48;
  const dimsBaseKey = `${externalWidth}:${externalHeight}`;
  const [draftDims, setDraftDims] = useState<{
    baseKey: string;
    width: number;
    height: number;
  } | null>(null);
  const logoWidth = draftDims?.baseKey === dimsBaseKey ? draftDims.width : externalWidth;
  const logoHeight = draftDims?.baseKey === dimsBaseKey ? draftDims.height : externalHeight;
  const [lockRatio, setLockRatio] = useState(true);
  const [naturalRatio, setNaturalRatio] = useState<number>(76 / 48);

  const handleImageLoad = (e: React.SyntheticEvent<HTMLImageElement>) => {
    const img = e.currentTarget;
    if (img.naturalWidth > 0 && img.naturalHeight > 0) {
      setNaturalRatio(img.naturalWidth / img.naturalHeight);
    }
  };

  const handleSelectLogo = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const rawFile = e.target.files?.[0];
    e.target.value = "";
    if (!rawFile) return;

    const validation = isValidCompanyLogoFile(rawFile);
    if (validation === "invalid_type") {
      toast.error(t.settings.branding.logoInvalidType);
      return;
    }
    if (validation === "too_large") {
      toast.error(t.settings.branding.logoTooLarge);
      return;
    }

    setUploading(true);
    setProgress(0);
    try {
      const uploadable = await prepareImageFileForUpload(rawFile);
      const updated = await companyApi.uploadLogo(uploadable, setProgress);
      onSettingsUpdated(updated);
      await onLogoChanged(true);
      toast.success(t.settings.branding.logoUploadedToast);
    } catch (err) {
      toast.error(
        err instanceof ApiError
          ? err.message
          : err instanceof Error
            ? err.message
            : t.common.unexpectedError
      );
    } finally {
      setUploading(false);
      setProgress(0);
    }
  };

  const handleDeleteLogo = async () => {
    setRemoving(true);
    try {
      const updated = await companyApi.deleteLogo();
      onSettingsUpdated(updated);
      await onLogoChanged(false);
      toast.success(t.settings.branding.logoDeletedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setRemoving(false);
    }
  };

  const handleWidthChange = (nextW: number) => {
    const clampedW = Math.max(16, Math.min(300, Math.round(nextW || 16)));
    const nextH =
      lockRatio && naturalRatio > 0
        ? Math.max(12, Math.min(200, Math.round(clampedW / naturalRatio)))
        : logoHeight;
    setDraftDims({ baseKey: dimsBaseKey, width: clampedW, height: nextH });
  };

  const handleHeightChange = (nextH: number) => {
    const clampedH = Math.max(12, Math.min(200, Math.round(nextH || 12)));
    const nextW =
      lockRatio && naturalRatio > 0
        ? Math.max(16, Math.min(300, Math.round(clampedH * naturalRatio)))
        : logoWidth;
    setDraftDims({ baseKey: dimsBaseKey, width: nextW, height: clampedH });
  };

  const handleSaveDimensions = async () => {
    setSavingDims(true);
    try {
      const updated = await companyApi.updateBranding({
        brandPrimaryColor: settings.brandPrimaryColor ?? null,
        brandSecondaryColor: settings.brandSecondaryColor ?? null,
        brandAccentColor: settings.brandAccentColor ?? null,
        logoWidthPt: logoWidth,
        logoHeightPt: logoHeight,
      });
      onSettingsUpdated(updated);
      setDraftDims(null);
      toast.success("Default logo dimensions saved.");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingDims(false);
    }
  };

  return (
    <div className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
      <div>
        <h3 className="text-base font-bold text-slate-900">{t.settings.branding.logoTitle}</h3>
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
            alt={companyName || "Company Logo"}
            onLoad={handleImageLoad}
            style={{ maxWidth: `${Math.min(240, logoWidth * 1.6)}px`, maxHeight: `${Math.min(120, logoHeight * 1.6)}px` }}
            className="object-contain"
          />
        ) : (
          <p className="max-w-xs text-center text-xs text-slate-500">
            {t.settings.branding.noLogoYet}
          </p>
        )}
      </div>

      {uploading && (
        <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
          <div
            className="h-full bg-indigo-600 transition-all"
            style={{ width: `${Math.max(15, progress)}%` }}
          />
        </div>
      )}

      <input
        ref={logoInputRef}
        type="file"
        accept="image/png,image/jpeg,image/svg+xml,.png,.jpg,.jpeg,.svg"
        onChange={(e) => void handleSelectLogo(e)}
        className="hidden"
      />

      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => logoInputRef.current?.click()}
          disabled={uploading || removing}
          className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
        >
          <ImageUp className="h-4 w-4" />
          <span>
            {uploading
              ? `${t.common.loading} ${progress > 0 ? `${progress}%` : ""}`
              : settings.hasLogo
                ? t.settings.branding.replaceLogo
                : t.settings.branding.selectLogo}
          </span>
        </button>
        {settings.hasLogo && (
          <button
            type="button"
            onClick={() => void handleDeleteLogo()}
            disabled={uploading || removing}
            className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100 disabled:opacity-50"
          >
            <Trash2 className="h-4 w-4" />
            <span>{t.settings.branding.removeLogo}</span>
          </button>
        )}
      </div>

      {/* Default Logo Dimensions */}
      <div className="border-t border-slate-100 pt-3">
        <div className="mb-2 flex items-center justify-between">
          <span className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
            Default PDF Logo Dimensions (pt)
          </span>
          <button
            type="button"
            onClick={() => setLockRatio((v) => !v)}
            title="Lock aspect ratio"
            className={`inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-[11px] font-medium ${
              lockRatio
                ? "bg-indigo-50 text-indigo-700"
                : "bg-slate-100 text-slate-600"
            }`}
          >
            {lockRatio ? <Link2 className="h-3 w-3" /> : <Link2Off className="h-3 w-3" />}
            <span>{lockRatio ? "Ratio locked" : "Free ratio"}</span>
          </button>
        </div>
        <div className="flex flex-wrap items-end gap-2">
          <label className="flex-1 min-w-[90px] space-y-1">
            <span className="text-[11px] text-slate-500">Width (pt)</span>
            <input
              type="number"
              min={16}
              max={300}
              value={logoWidth}
              onChange={(e) => handleWidthChange(Number(e.target.value))}
              className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs tabular-nums"
            />
          </label>
          <label className="flex-1 min-w-[90px] space-y-1">
            <span className="text-[11px] text-slate-500">Height (pt)</span>
            <input
              type="number"
              min={12}
              max={200}
              value={logoHeight}
              onChange={(e) => handleHeightChange(Number(e.target.value))}
              className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs tabular-nums"
            />
          </label>
          <button
            type="button"
            disabled={savingDims}
            onClick={() => void handleSaveDimensions()}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <Save className="h-3.5 w-3.5" />
            <span>{savingDims ? "..." : "Save"}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
