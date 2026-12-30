"use client";

import React, { useState } from "react";
import { FileDown } from "lucide-react";
import { ApiError } from "@/lib/api-client";
import { saveDownloadedFile, type DownloadedFilePayload } from "@/lib/file-saver";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import { CustomerWhatsAppButton } from "@/components/whatsapp/CustomerWhatsAppButton";

export function fillTemplate(template: string, values: Record<string, string>): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) => values[key] ?? "");
}

interface PdfShareActionsProps {
  customerPhone?: string | null;
  disabledReason?: string;
  documentTitle: string;
  defaultFileName: string;
  fetchPdf: () => Promise<DownloadedFilePayload>;
  onSavedToast: string;
  onErrorToast?: string;
  compact?: boolean;
}

export function PdfShareActions({
  customerPhone,
  disabledReason,
  documentTitle,
  defaultFileName,
  fetchPdf,
  onSavedToast,
  onErrorToast,
  compact = false,
}: PdfShareActionsProps) {
  const { t } = useLocale();
  const toast = useToast();
  const [busy, setBusy] = useState(false);

  const handleGenerate = async () => {
    setBusy(true);
    try {
      const result = await saveDownloadedFile({
        title: documentTitle,
        defaultFileName,
        mimeType: "application/pdf",
        fetchFile: () => fetchPdf(),
      });
      if (result.status === "saved") toast.success(onSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : onErrorToast || t.common.unexpectedError);
    } finally {
      setBusy(false);
    }
  };

  const pdfClass = compact
    ? "inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
    : "inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50";

  return (
    <div className="no-print inline-flex flex-wrap items-center gap-1.5">
      <button
        type="button"
        onClick={() => void handleGenerate()}
        disabled={busy}
        title={t.whatsappShare.generatePdf}
        className={pdfClass}
      >
        <FileDown className={compact ? "h-3.5 w-3.5" : "h-4 w-4"} />
        <span className={compact ? "hidden xl:inline" : ""}>{t.whatsappShare.generatePdf}</span>
      </button>
      <CustomerWhatsAppButton
        customerPhone={customerPhone}
        disabledReason={disabledReason}
        compact={compact}
      />
    </div>
  );
}
