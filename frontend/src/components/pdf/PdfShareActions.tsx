"use client";

import React, { useState } from "react";
import { FileDown, MessageCircle } from "lucide-react";
import { ApiError } from "@/lib/api-client";
import { saveDownloadedFile, type DownloadedFilePayload } from "@/lib/file-saver";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import {
  normalizeWhatsAppPhone,
  openCustomerWhatsApp,
} from "@/lib/whatsapp-share";

export function fillTemplate(template: string, values: Record<string, string>): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) => values[key] ?? "");
}

interface PdfShareActionsProps {
  customerPhone?: string | null;
  disabledReason?: string;
  documentTitle: string;
  defaultFileName: string;
  fetchPdf: () => Promise<DownloadedFilePayload>;
  buildMessage: (savedFileName: string) => string;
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
  buildMessage,
  onSavedToast,
  onErrorToast,
  compact = false,
}: PdfShareActionsProps) {
  const { t } = useLocale();
  const toast = useToast();
  const [busy, setBusy] = useState<"pdf" | "share" | null>(null);

  const phone = disabledReason ? null : normalizeWhatsAppPhone(customerPhone);
  const shareDisabledReason = disabledReason || (!phone ? t.whatsappShare.noValidPhone : "");

  const generate = async () => {
    const result = await saveDownloadedFile({
      title: documentTitle,
      defaultFileName,
      mimeType: "application/pdf",
      fetchFile: () => fetchPdf(),
    });
    return result;
  };

  const handleGenerate = async () => {
    setBusy("pdf");
    try {
      const result = await generate();
      if (result.status === "saved") toast.success(onSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : onErrorToast || t.common.unexpectedError);
    } finally {
      setBusy(null);
    }
  };

  const handleOpenWhatsApp = async () => {
    if (busy !== null || !phone) return;
    setBusy("share");
    try {
      const result = await openCustomerWhatsApp({
        customerPhone: phone,
        message: buildMessage(defaultFileName),
      });

      if (result.status === "invalid_phone") {
        toast.error(t.whatsappShare.noValidPhone);
      } else if (result.status === "error") {
        toast.error(t.whatsappShare.openFailedError);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : onErrorToast || t.common.unexpectedError);
    } finally {
      setBusy(null);
    }
  };

  const pdfClass = compact
    ? "inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
    : "inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50";
  const shareClass = compact
    ? "inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100 disabled:cursor-not-allowed disabled:opacity-50"
    : "inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50";

  return (
    <div className="no-print inline-flex flex-wrap items-center gap-1.5">
      <button
        type="button"
        onClick={() => void handleGenerate()}
        disabled={busy !== null}
        title={t.whatsappShare.generatePdf}
        className={pdfClass}
      >
        <FileDown className={compact ? "h-3.5 w-3.5" : "h-4 w-4"} />
        <span className={compact ? "hidden xl:inline" : ""}>{t.whatsappShare.generatePdf}</span>
      </button>
      <span title={shareDisabledReason || t.whatsappShare.attachHint}>
        <button
          type="button"
          onClick={() => void handleOpenWhatsApp()}
          disabled={busy !== null || !phone}
          aria-label={t.whatsappShare.generateAndShare}
          className={shareClass}
        >
          <MessageCircle className={compact ? "h-3.5 w-3.5" : "h-4 w-4"} />
          <span className={compact ? "hidden xl:inline" : ""}>
            {compact ? t.whatsappShare.shareShort : t.whatsappShare.generateAndShare}
          </span>
        </button>
      </span>
    </div>
  );
}
