"use client";

import React, { useEffect, useId, useRef, useState } from "react";
import { validateWhatsAppAttachmentFile } from "@/lib/whatsapp";

interface WhatsAppAttachmentUploadProps {
  mode: "DOCUMENT" | "IMAGE";
  file: File | null;
  onFileChange: (file: File | null) => void;
  saleId?: string | null;
  useLatestSalePdf?: boolean;
  onUseLatestSalePdfChange?: (value: boolean) => void;
  disabled?: boolean;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function WhatsAppAttachmentUpload({
  mode,
  file,
  onFileChange,
  saleId,
  useLatestSalePdf = false,
  onUseLatestSalePdfChange,
  disabled = false,
}: WhatsAppAttachmentUploadProps) {
  const inputId = useId();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [dragging, setDragging] = useState(false);
  const [validationError, setValidationError] = useState<string | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);

  useEffect(() => {
    const current = previewUrl;
    return () => {
      if (current) {
        URL.revokeObjectURL(current);
      }
    };
  }, [previewUrl]);

  const clearPreview = () => {
    setPreviewUrl(null);
  };

  const handleSelect = (incoming: File | null) => {
    if (!incoming) return;
    const error = validateWhatsAppAttachmentFile(incoming, mode);
    if (error) {
      setValidationError(error);
      return;
    }
    setValidationError(null);
    onUseLatestSalePdfChange?.(false);
    setPreviewUrl(mode === "IMAGE" ? URL.createObjectURL(incoming) : null);
    onFileChange(incoming);
    if (inputRef.current) {
      inputRef.current.value = "";
    }
  };

  const accept =
    mode === "DOCUMENT"
      ? ".pdf,application/pdf"
      : ".jpg,.jpeg,.png,image/jpeg,image/png";

  return (
    <div className="space-y-3">
      {mode === "DOCUMENT" && saleId && onUseLatestSalePdfChange && (
        <label className="flex cursor-pointer items-center gap-2.5 rounded-md border border-emerald-200 bg-emerald-50/70 px-3 py-2.5 text-sm text-emerald-950">
          <input
            type="checkbox"
            checked={useLatestSalePdf}
            disabled={disabled}
            onChange={(e) => {
              const checked = e.target.checked;
              onUseLatestSalePdfChange(checked);
              if (checked) {
                setValidationError(null);
                clearPreview();
                onFileChange(null);
              }
            }}
            className="h-4 w-4 rounded border-emerald-400 text-emerald-700"
          />
          <span>
            Usar automaticamente o <strong>último PDF gerado da venda</strong> (comprovante atualizado)
          </span>
        </label>
      )}

      {!useLatestSalePdf && (
        <div
          onDragOver={(e) => {
            e.preventDefault();
            if (!disabled) setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            if (!disabled && e.dataTransfer.files.length > 0) {
              handleSelect(e.dataTransfer.files[0]);
            }
          }}
          className={`rounded-md border-2 border-dashed p-4 text-center transition-colors ${
            dragging
              ? "border-emerald-500 bg-emerald-50"
              : "border-zinc-300 bg-zinc-50"
          }`}
        >
          <input
            id={inputId}
            ref={inputRef}
            type="file"
            accept={accept}
            disabled={disabled}
            onChange={(e) => handleSelect(e.target.files?.[0] ?? null)}
            className="hidden"
          />
          <p className="text-sm text-zinc-700">
            Arraste o arquivo aqui ou{" "}
            <button
              type="button"
              disabled={disabled}
              onClick={() => inputRef.current?.click()}
              className="font-semibold text-emerald-700 underline hover:text-emerald-800 disabled:opacity-50"
            >
              selecione do computador
            </button>
          </p>
          <p className="mt-1 text-xs text-zinc-500">
            {mode === "DOCUMENT"
              ? "Somente PDF · Tamanho máximo: 16 MB"
              : "Somente JPG, JPEG ou PNG · Tamanho máximo: 5 MB"}
          </p>
        </div>
      )}

      {validationError && (
        <p role="alert" className="text-xs font-medium text-red-700">
          {validationError}
        </p>
      )}

      {file && !useLatestSalePdf && (
        <div className="flex items-center justify-between gap-3 rounded-md border border-zinc-200 bg-white px-3 py-2 text-sm">
          <div className="flex min-w-0 items-center gap-3">
            {mode === "IMAGE" && previewUrl ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={previewUrl}
                alt={file.name}
                className="h-10 w-10 shrink-0 rounded border border-zinc-200 object-cover"
              />
            ) : (
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded border border-red-200 bg-red-50 text-xs font-bold text-red-700">
                PDF
              </span>
            )}
            <div className="min-w-0">
              <p className="truncate font-medium text-zinc-900">{file.name}</p>
              <p className="text-xs text-zinc-500">
                {file.type || (mode === "DOCUMENT" ? "application/pdf" : "image")} ·{" "}
                {formatBytes(file.size)}
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={disabled}
            onClick={() => {
              setValidationError(null);
              clearPreview();
              onFileChange(null);
            }}
            className="rounded border border-red-200 px-2.5 py-1 text-xs font-medium text-red-700 hover:bg-red-50 disabled:opacity-50"
          >
            Remover
          </button>
        </div>
      )}
    </div>
  );
}
