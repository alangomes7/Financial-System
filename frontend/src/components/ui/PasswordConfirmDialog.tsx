"use client";

import React, { useEffect, useState } from "react";
import { Lock } from "lucide-react";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { useLocale } from "@/lib/i18n";

export interface PasswordConfirmPayload {
  password: string;
  reason: string;
  excludePendingPayments: boolean;
}

interface PasswordConfirmDialogProps {
  open: boolean;
  onClose: () => void;
  onConfirm: (payload: PasswordConfirmPayload) => Promise<void> | void;
  title: string;
  message: string;
  confirmLabel?: string;
  showReason?: boolean;
  showExcludePendingCheckbox?: boolean;
  loading?: boolean;
}

export function PasswordConfirmDialog({
  open,
  onClose,
  onConfirm,
  title,
  message,
  confirmLabel,
  showReason = true,
  showExcludePendingCheckbox = true,
  loading = false,
}: PasswordConfirmDialogProps) {
  const { t } = useLocale();
  const [password, setPassword] = useState("");
  const [reason, setReason] = useState("");
  const [excludePendingPayments, setExcludePendingPayments] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!open) {
      setPassword("");
      setReason("");
      setExcludePendingPayments(true);
      setError("");
    }
  }, [open]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!password.trim()) {
      setError(t.sales.passwordRequired);
      return;
    }
    setError("");
    await onConfirm({
      password,
      reason: reason.trim(),
      excludePendingPayments,
    });
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      size="sm"
      footer={
        <>
          <button
            type="button"
            onClick={onClose}
            disabled={loading}
            className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            {t.common.cancel}
          </button>
          <button
            type="submit"
            form="password-confirm-form"
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
          >
            <Lock className="h-4 w-4" />
            <span>{loading ? t.common.saving : confirmLabel || t.common.confirm}</span>
          </button>
        </>
      }
    >
      <form id="password-confirm-form" onSubmit={handleSubmit} className="space-y-4">
        <p className="text-sm leading-relaxed text-slate-600">{message}</p>

        {showExcludePendingCheckbox && (
          <label className="flex cursor-pointer items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50/70 p-3 text-xs text-amber-900">
            <input
              type="checkbox"
              checked={excludePendingPayments}
              onChange={(e) => setExcludePendingPayments(e.target.checked)}
              className="mt-0.5 h-4 w-4 rounded border-amber-300 text-rose-600 focus:ring-rose-500"
            />
            <span>{t.sales.excludePendingPaymentsLabel}</span>
          </label>
        )}

        {showReason && (
          <FormField label={t.sales.cancelReasonLabel} hint={t.common.optional}>
            <textarea
              rows={2}
              maxLength={500}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        )}

        <FormField label={t.sales.passwordLabel} error={error} required>
          <input
            type="password"
            required
            autoComplete="current-password"
            value={password}
            onChange={(e) => {
              setPassword(e.target.value);
              if (error) setError("");
            }}
            className={inputClassName}
          />
        </FormField>
      </form>
    </Modal>
  );
}
