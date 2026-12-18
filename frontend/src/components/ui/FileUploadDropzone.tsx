"use client";

import React, { useEffect, useMemo, useRef, useState } from "react";
import { Download, Eye, FileText, Paperclip, RefreshCw, Trash2, Upload } from "lucide-react";
import { formatFileSize } from "@/lib/format";
import {
  isValidReminderAttachmentFile,
  MAX_REMINDER_ATTACHMENTS,
} from "@/lib/file-validation";
import { useLocale } from "@/lib/i18n";
import type { ReminderAttachmentResponse } from "@/types/api";

function PendingFilePreview({ file }: { file: File }) {
  const isImage = file.type.startsWith("image/");
  const [thumbUrl, setThumbUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!isImage) {
      setThumbUrl(null);
      return;
    }
    const url = URL.createObjectURL(file);
    setThumbUrl(url);
    return () => {
      URL.revokeObjectURL(url);
    };
  }, [file, isImage]);

  if (thumbUrl) {
    return (
      /* eslint-disable-next-line @next/next/no-img-element */
      <img
        src={thumbUrl}
        alt={file.name}
        className="h-9 w-9 shrink-0 rounded-lg border border-slate-200 object-cover"
      />
    );
  }

  return (
    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-rose-200 bg-rose-50 text-rose-600">
      <FileText className="h-4 w-4" />
    </div>
  );
}

export function FileUploadDropzone({
  existingAttachments = [],
  pendingFiles,
  onAddFiles,
  onRemovePendingFile,
  onReplacePendingFile,
  onRemoveExistingAttachment,
  onViewExisting,
  onDownloadExisting,
  uploadProgress,
  disabled = false,
}: {
  existingAttachments?: ReminderAttachmentResponse[];
  pendingFiles: File[];
  onAddFiles: (files: File[]) => void;
  onRemovePendingFile: (index: number) => void;
  onReplacePendingFile: (index: number, file: File) => void;
  onRemoveExistingAttachment?: (id: string) => void;
  onViewExisting?: (att: ReminderAttachmentResponse) => void;
  onDownloadExisting?: (att: ReminderAttachmentResponse) => void;
  uploadProgress?: number | null;
  disabled?: boolean;
}) {
  const { t } = useLocale();
  const addInputRef = useRef<HTMLInputElement | null>(null);
  const replaceInputRef = useRef<HTMLInputElement | null>(null);
  const [replaceIndex, setReplaceIndex] = useState<number | null>(null);
  const [dragging, setDragging] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);

  const totalCount = existingAttachments.length + pendingFiles.length;
  const remainingSlots = useMemo(
    () => Math.max(0, MAX_REMINDER_ATTACHMENTS - totalCount),
    [totalCount]
  );

  const validateAndAdd = (incoming: FileList | File[]) => {
    const files = Array.from(incoming);
    if (files.length === 0) return;

    if (files.length > remainingSlots) {
      setLocalError(t.reminders.attachmentMaxFiles);
      return;
    }

    const valid: File[] = [];
    for (const file of files) {
      const err = isValidReminderAttachmentFile(file);
      if (err === "too_large") {
        setLocalError(`${file.name}: ${t.reminders.attachmentTooLarge}`);
        return;
      }
      if (err === "invalid_type") {
        setLocalError(`${file.name}: ${t.reminders.attachmentInvalidType}`);
        return;
      }
      valid.push(file);
    }

    setLocalError(null);
    onAddFiles(valid);
  };

  const handleReplaceChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    const targetIdx = replaceIndex;
    setReplaceIndex(null);
    if (!file || targetIdx === null) return;

    const err = isValidReminderAttachmentFile(file);
    if (err === "too_large") {
      setLocalError(`${file.name}: ${t.reminders.attachmentTooLarge}`);
      return;
    }
    if (err === "invalid_type") {
      setLocalError(`${file.name}: ${t.reminders.attachmentInvalidType}`);
      return;
    }

    setLocalError(null);
    onReplacePendingFile(targetIdx, file);
  };

  return (
    <div className="space-y-3 rounded-xl border border-slate-200 bg-slate-50/70 p-3.5">
      <div className="flex items-center justify-between gap-2">
        <span className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-slate-500">
          <Paperclip className="h-3.5 w-3.5" />
          <span>
            {t.reminders.attachments} ({totalCount}/{MAX_REMINDER_ATTACHMENTS})
          </span>
        </span>
        <button
          type="button"
          disabled={disabled || remainingSlots === 0}
          onClick={() => addInputRef.current?.click()}
          className="inline-flex items-center gap-1.5 rounded-lg border border-indigo-200 bg-white px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-50 disabled:opacity-50"
        >
          <Upload className="h-3.5 w-3.5" />
          <span>{t.reminders.selectFiles}</span>
        </button>
      </div>

      <input
        ref={addInputRef}
        type="file"
        multiple
        accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp"
        onChange={(e) => {
          if (e.target.files) {
            validateAndAdd(e.target.files);
          }
          e.target.value = "";
        }}
        disabled={disabled}
        className="hidden"
      />
      <input
        ref={replaceInputRef}
        type="file"
        accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp"
        onChange={handleReplaceChange}
        disabled={disabled}
        className="hidden"
      />

      {/* Dropzone */}
      <div
        role="button"
        tabIndex={0}
        onClick={() => {
          if (!disabled && remainingSlots > 0) addInputRef.current?.click();
        }}
        onKeyDown={(e) => {
          if ((e.key === "Enter" || e.key === " ") && !disabled && remainingSlots > 0) {
            e.preventDefault();
            addInputRef.current?.click();
          }
        }}
        onDragOver={(e) => {
          e.preventDefault();
          if (!disabled && remainingSlots > 0) setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragging(false);
          if (!disabled && remainingSlots > 0 && e.dataTransfer.files) {
            validateAndAdd(e.dataTransfer.files);
          }
        }}
        className={`flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-4 py-4 text-center transition ${
          dragging
            ? "border-indigo-500 bg-indigo-50/70"
            : "border-slate-300 bg-white hover:border-indigo-300 hover:bg-slate-50"
        } ${disabled || remainingSlots === 0 ? "cursor-not-allowed opacity-60" : ""}`}
      >
        <Upload className="mb-1.5 h-5 w-5 text-indigo-600" />
        <p className="text-xs font-semibold text-slate-700">{t.reminders.dropFilesHint}</p>
        <p className="mt-0.5 text-[11px] text-slate-500">{t.reminders.attachmentLimitsHint}</p>
      </div>

      {typeof uploadProgress === "number" && (
        <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-200">
          <div
            className="h-full bg-indigo-600 transition-all duration-150"
            style={{ width: `${uploadProgress}%` }}
          />
        </div>
      )}

      {localError && <p className="text-xs font-medium text-rose-600">{localError}</p>}

      {/* Existing saved attachments */}
      {existingAttachments.length > 0 && (
        <div className="space-y-1.5">
          {existingAttachments.map((att) => (
            <div
              key={att.id}
              className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs"
            >
              <div className="flex min-w-0 items-center gap-2.5">
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
                  <FileText className="h-4 w-4" />
                </div>
                <div className="min-w-0">
                  <p className="truncate font-semibold text-slate-900">{att.fileName}</p>
                  <p className="text-[11px] text-slate-500">
                    {att.fileType} · {formatFileSize(att.fileSize)} ·{" "}
                    <span className="text-emerald-700">{t.reminders.uploadedBadge}</span>
                  </p>
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-1">
                {onViewExisting && (
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onViewExisting(att)}
                    title={t.reminders.viewAttachment}
                    className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-indigo-600"
                  >
                    <Eye className="h-3.5 w-3.5" />
                  </button>
                )}
                {onDownloadExisting && (
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onDownloadExisting(att)}
                    title={t.reminders.downloadAttachment}
                    className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-indigo-600"
                  >
                    <Download className="h-3.5 w-3.5" />
                  </button>
                )}
                {onRemoveExistingAttachment && (
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onRemoveExistingAttachment(att.id)}
                    title={t.reminders.removeFile}
                    className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-50"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Selected files waiting to upload */}
      {pendingFiles.length > 0 && (
        <div className="space-y-1.5">
          {pendingFiles.map((file, idx) => (
            <div
              key={`${file.name}-${file.size}-${idx}`}
              className="flex items-center justify-between gap-2 rounded-xl border border-indigo-200 bg-white px-3 py-2 text-xs"
            >
              <div className="flex min-w-0 items-center gap-2.5">
                <PendingFilePreview file={file} />
                <div className="min-w-0">
                  <p className="truncate font-semibold text-slate-900">{file.name}</p>
                  <p className="text-[11px] text-slate-500">
                    {file.type || "file"} · {formatFileSize(file.size)} ·{" "}
                    <span className="text-indigo-600">{t.reminders.pendingUploadBadge}</span>
                  </p>
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-1">
                <button
                  type="button"
                  disabled={disabled}
                  onClick={() => {
                    setReplaceIndex(idx);
                    replaceInputRef.current?.click();
                  }}
                  title={t.reminders.replaceFile}
                  className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-indigo-600"
                >
                  <RefreshCw className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  disabled={disabled}
                  onClick={() => onRemovePendingFile(idx)}
                  title={t.reminders.removeFile}
                  className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-50"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
