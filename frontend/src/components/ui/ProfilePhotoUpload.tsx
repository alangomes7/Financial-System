"use client";

import React, { useMemo, useRef, useState, useSyncExternalStore } from "react";
import { Camera, Trash2, Upload, User } from "lucide-react";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { formatFileSize } from "@/lib/format";
import { isValidCustomerPhotoFile } from "@/lib/file-validation";
import { useLocale } from "@/lib/i18n";

function useFileObjectUrl(file: File | null): string | null {
  const store = useMemo(() => {
    if (!file) {
      return {
        subscribe: () => () => {},
        getSnapshot: () => null as string | null,
      };
    }

    let currentUrl: string | null = null;
    const listeners = new Set<() => void>();

    return {
      subscribe: (onStoreChange: () => void) => {
        listeners.add(onStoreChange);
        if (!currentUrl && typeof URL !== "undefined") {
          currentUrl = URL.createObjectURL(file);
          onStoreChange();
        }
        return () => {
          listeners.delete(onStoreChange);
          if (listeners.size === 0 && currentUrl) {
            URL.revokeObjectURL(currentUrl);
            currentUrl = null;
          }
        };
      },
      getSnapshot: () => currentUrl,
    };
  }, [file]);

  return useSyncExternalStore(store.subscribe, store.getSnapshot, () => null);
}

export function ProfilePhotoUpload({
  customerId,
  customerName,
  existingPhoto,
  existingUpdatedAt,
  selectedFile,
  removeExisting,
  onSelectFile,
  onRemovePhoto,
  uploadProgress,
  disabled = false,
}: {
  customerId?: string;
  customerName: string;
  existingPhoto?: string | null;
  existingUpdatedAt?: string;
  selectedFile: File | null;
  removeExisting: boolean;
  onSelectFile: (file: File | null) => void;
  onRemovePhoto: () => void;
  uploadProgress?: number | null;
  disabled?: boolean;
}) {
  const { t } = useLocale();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const previewUrl = useFileObjectUrl(selectedFile);
  const [localError, setLocalError] = useState<string | null>(null);

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] || null;
    e.target.value = "";
    if (!file) return;

    const validation = isValidCustomerPhotoFile(file);
    if (validation === "too_large") {
      setLocalError(t.customers.photoTooLarge);
      return;
    }
    if (validation === "invalid_type") {
      setLocalError(t.customers.photoInvalidType);
      return;
    }

    setLocalError(null);
    onSelectFile(file);
  };

  const hasExisting = Boolean(existingPhoto && !removeExisting);
  const hasAnyPhoto = Boolean(previewUrl || hasExisting);

  return (
    <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3.5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-3.5">
          {previewUrl ? (
            /* eslint-disable-next-line @next/next/no-img-element */
            <img
              src={previewUrl}
              alt={customerName || t.customers.profilePhoto}
              className="h-16 w-16 shrink-0 rounded-full border border-indigo-200 object-cover bg-white shadow-xs"
            />
          ) : hasExisting && customerId ? (
            <CustomerAvatar
              customerId={customerId}
              name={customerName || "?"}
              photo={existingPhoto}
              updatedAt={existingUpdatedAt}
              size="xl"
            />
          ) : (
            <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-400">
              <User className="h-7 w-7" />
            </div>
          )}

          <div className="min-w-0">
            <p className="text-xs font-bold uppercase tracking-wide text-slate-600">
              {t.customers.profilePhoto}{" "}
              <span className="font-normal normal-case text-slate-400">
                ({t.common.optional})
              </span>
            </p>
            <p className="mt-0.5 text-xs text-slate-500">{t.customers.photoHint}</p>
            {selectedFile && (
              <p className="mt-1 truncate text-xs font-medium text-indigo-700">
                {selectedFile.name} ({formatFileSize(selectedFile.size)})
              </p>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <input
            ref={inputRef}
            type="file"
            accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
            onChange={handleFileChange}
            disabled={disabled}
            className="hidden"
          />
          <button
            type="button"
            disabled={disabled}
            onClick={() => inputRef.current?.click()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-white px-3 py-1.5 text-xs font-semibold text-indigo-700 shadow-2xs transition hover:bg-indigo-50 disabled:opacity-50"
          >
            {hasAnyPhoto ? (
              <Camera className="h-3.5 w-3.5" />
            ) : (
              <Upload className="h-3.5 w-3.5" />
            )}
            <span>
              {hasAnyPhoto ? t.customers.replacePhoto : t.customers.uploadPhoto}
            </span>
          </button>

          {hasAnyPhoto && (
            <button
              type="button"
              disabled={disabled}
              onClick={() => {
                setLocalError(null);
                onRemovePhoto();
              }}
              className="inline-flex items-center gap-1 rounded-xl border border-rose-200 bg-white px-3 py-1.5 text-xs font-semibold text-rose-600 transition hover:bg-rose-50 disabled:opacity-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
              <span>{t.customers.removePhoto}</span>
            </button>
          )}
        </div>
      </div>

      {typeof uploadProgress === "number" && (
        <div className="mt-3">
          <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-200">
            <div
              className="h-full bg-indigo-600 transition-all duration-150"
              style={{ width: `${uploadProgress}%` }}
            />
          </div>
        </div>
      )}

      {localError && (
        <p className="mt-2 text-xs font-medium text-rose-600">{localError}</p>
      )}
    </div>
  );
}
