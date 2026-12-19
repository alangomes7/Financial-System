"use client";

import React, { useEffect, useRef, useState } from "react";
import { ExternalLink, FileDown, MessageCircle } from "lucide-react";
import { Modal } from "@/components/ui/Modal";
import { ApiError } from "@/lib/api-client";
import { saveDownloadedFile, type DownloadedFilePayload } from "@/lib/file-saver";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import {
  buildWhatsAppShareUrl,
  normalizeWhatsAppPhone,
  openWhatsAppUrl,
} from "@/lib/whatsapp-share";

export function fillTemplate(template: string, values: Record<string, string>): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) => values[key] ?? "");
}

interface ShareDialogState {
  fileName: string;
  filePath?: string;
  objectUrl: string | null;
  whatsappUrl: string;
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
  const [openingWhatsApp, setOpeningWhatsApp] = useState(false);
  const [shareDialog, setShareDialog] = useState<ShareDialogState | null>(null);
  const objectUrlRef = useRef<string | null>(null);

  useEffect(() => {
    return () => {
      if (objectUrlRef.current) {
        URL.revokeObjectURL(objectUrlRef.current);
        objectUrlRef.current = null;
      }
    };
  }, []);

  const phone = disabledReason ? null : normalizeWhatsAppPhone(customerPhone);
  const shareDisabledReason = disabledReason || (!phone ? t.whatsappShare.noValidPhone : "");

  const generate = async (onBlob?: (blob: Blob) => void) => {
    const result = await saveDownloadedFile({
      title: documentTitle,
      defaultFileName,
      mimeType: "application/pdf",
      fetchFile: async () => {
        const payload = await fetchPdf();
        onBlob?.(payload.blob);
        return payload;
      },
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

  const handleShare = async () => {
    if (busy !== null || !phone) return;
    setBusy("share");
    try {
      let capturedBlob: Blob | null = null;
      const result = await generate((blob) => {
        capturedBlob = blob;
      });
      if (result.status !== "saved") return;

      const savedName =
        ("fileName" in result && typeof result.fileName === "string" && result.fileName) ||
        defaultFileName;
      const savedPath =
        "filePath" in result && typeof result.filePath === "string" ? result.filePath : undefined;

      if (objectUrlRef.current) {
        URL.revokeObjectURL(objectUrlRef.current);
        objectUrlRef.current = null;
      }
      const nextObjectUrl = capturedBlob ? URL.createObjectURL(capturedBlob) : null;
      objectUrlRef.current = nextObjectUrl;

      const url = buildWhatsAppShareUrl(phone, buildMessage(savedName));
      if (!url) {
        toast.error(t.whatsappShare.noValidPhone);
        return;
      }

      setShareDialog({
        fileName: savedName,
        filePath: savedPath,
        objectUrl: nextObjectUrl,
        whatsappUrl: url,
      });

      const openResult = await openWhatsAppUrl(url);
      if (openResult.status === "opened") {
        toast.info(t.whatsappShare.manualAttachNotice);
      } else if (openResult.status === "error") {
        toast.error(t.whatsappShare.openFailedError);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : onErrorToast || t.common.unexpectedError);
    } finally {
      setBusy(null);
    }
  };

  const handleReopenWhatsApp = async () => {
    if (!shareDialog || openingWhatsApp) return;
    setOpeningWhatsApp(true);
    try {
      const openResult = await openWhatsAppUrl(shareDialog.whatsappUrl);
      if (openResult.status === "error") {
        toast.error(t.whatsappShare.openFailedError);
      }
    } finally {
      setOpeningWhatsApp(false);
    }
  };

  const handleOpenPdf = () => {
    if (!shareDialog?.objectUrl || typeof window === "undefined") return;
    window.open(shareDialog.objectUrl, "_blank", "noopener,noreferrer");
  };

  const handleCloseDialog = () => {
    setShareDialog(null);
  };

  const pdfClass = compact
    ? "inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
    : "inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50";
  const shareClass = compact
    ? "inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100 disabled:cursor-not-allowed disabled:opacity-50"
    : "inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50";

  return (
    <>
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
            onClick={() => void handleShare()}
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

      <Modal
        open={shareDialog !== null}
        onClose={handleCloseDialog}
        title={t.whatsappShare.manualAttachTitle}
        size="md"
        footer={
          <>
            {shareDialog?.objectUrl && (
              <button
                type="button"
                onClick={handleOpenPdf}
                className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50"
              >
                <ExternalLink className="h-4 w-4" />
                <span>{t.whatsappShare.openPdf}</span>
              </button>
            )}
            <button
              type="button"
              onClick={() => void handleGenerate()}
              disabled={busy !== null}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <FileDown className="h-4 w-4" />
              <span>{t.whatsappShare.downloadAgain}</span>
            </button>
            <button
              type="button"
              onClick={() => void handleReopenWhatsApp()}
              disabled={openingWhatsApp}
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <MessageCircle className="h-4 w-4" />
              <span>{t.whatsappShare.reopenWhatsApp}</span>
            </button>
            <button
              type="button"
              onClick={handleCloseDialog}
              className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-3.5 py-2 text-sm font-semibold text-white hover:bg-slate-800"
            >
              {t.common.close}
            </button>
          </>
        }
      >
        <div className="space-y-4 text-sm text-slate-700">
          <p>{t.whatsappShare.manualAttachDescription}</p>
          {shareDialog && (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                {t.whatsappShare.savedFileLabel}
              </p>
              <p className="mt-1 break-all font-mono text-xs font-medium text-slate-900">
                {shareDialog.fileName}
              </p>
              {shareDialog.filePath && (
                <p className="mt-1 break-all font-mono text-[11px] text-slate-500">
                  {shareDialog.filePath}
                </p>
              )}
            </div>
          )}
        </div>
      </Modal>
    </>
  );
}
