"use client";

import React, { useState } from "react";
import { KeyRound } from "lucide-react";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { authApi, companyApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { isValidEmail } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";

export function OwnCredentialsFormFields({
  initialEmail,
  onSaved,
  onCancel,
  submitButtonFormId,
  onSubmittingChange,
  inlineActions = false,
}: {
  initialEmail: string;
  onSaved?: (updatedEmail: string) => void;
  onCancel?: () => void;
  submitButtonFormId?: string;
  onSubmittingChange?: (submitting: boolean) => void;
  inlineActions?: boolean;
}) {
  const { t } = useLocale();
  const toast = useToast();
  const { session, updateSessionEmail } = useAuth();

  const [emailDraft, setEmailDraft] = useState<{ base: string; value: string } | null>(null);
  const email = emailDraft?.base === initialEmail ? emailDraft.value : initialEmail;
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmNewPassword, setConfirmNewPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const setBusy = (val: boolean) => {
    setSubmitting(val);
    onSubmittingChange?.(val);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrors({});

    const trimmedEmail = email.trim();
    if (!isValidEmail(trimmedEmail)) {
      setErrors({ email: t.settings.invalidEmail });
      toast.error(t.settings.invalidEmail);
      return;
    }
    if (!currentPassword) {
      setErrors({ currentPassword: t.auth.currentPasswordRequired });
      toast.error(t.auth.currentPasswordRequired);
      return;
    }
    if (newPassword.length > 0) {
      if (newPassword.length < 8) {
        setErrors({ newPassword: t.auth.passwordTooShort });
        toast.error(t.auth.passwordTooShort);
        return;
      }
      if (newPassword === currentPassword) {
        setErrors({ newPassword: t.auth.passwordSameAsCurrent });
        toast.error(t.auth.passwordSameAsCurrent);
        return;
      }
    }
    if (newPassword !== confirmNewPassword) {
      setErrors({ confirmNewPassword: t.auth.passwordMismatch });
      toast.error(t.auth.passwordMismatch);
      return;
    }

    setBusy(true);
    try {
      const payload = {
        email: trimmedEmail,
        currentPassword,
        newPassword: newPassword.length > 0 ? newPassword : null,
      };
      const updated =
        session?.accountType === "SYSTEM_ADMIN"
          ? await authApi.updateAdminCredentials(payload)
          : await companyApi.updateMyCredentials(payload);
      updateSessionEmail(updated.email);
      setEmailDraft(null);
      setCurrentPassword("");
      setNewPassword("");
      setConfirmNewPassword("");
      toast.success(t.auth.ownCredentialsUpdatedToast);
      onSaved?.(updated.email);
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <form
      id={submitButtonFormId}
      onSubmit={(e) => void handleSubmit(e)}
      className="space-y-4"
    >
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <FormField label={t.auth.loginEmailLabel} error={errors.email} required>
          <input
            type="email"
            required
            maxLength={150}
            autoComplete="username"
            value={email}
            onChange={(e) => setEmailDraft({ base: initialEmail, value: e.target.value })}
            className={inputClassName}
          />
        </FormField>

        <FormField
          label={t.auth.currentPasswordLabel}
          error={errors.currentPassword}
          required
        >
          <input
            type="password"
            required
            autoComplete="current-password"
            value={currentPassword}
            onChange={(e) => setCurrentPassword(e.target.value)}
            className={inputClassName}
          />
        </FormField>

        <FormField
          label={t.auth.newPasswordLabel}
          hint={t.auth.newPasswordHint}
          error={errors.newPassword}
        >
          <input
            type="password"
            minLength={8}
            maxLength={100}
            autoComplete="new-password"
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            className={inputClassName}
          />
        </FormField>

        <FormField
          label={t.auth.confirmNewPasswordLabel}
          error={errors.confirmNewPassword}
        >
          <input
            type="password"
            minLength={8}
            maxLength={100}
            autoComplete="new-password"
            value={confirmNewPassword}
            onChange={(e) => setConfirmNewPassword(e.target.value)}
            className={inputClassName}
          />
        </FormField>
      </div>

      {inlineActions && (
        <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
          {onCancel && (
            <button
              type="button"
              disabled={submitting}
              onClick={onCancel}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
          )}
          <button
            type="submit"
            disabled={submitting}
            className="rounded-xl bg-indigo-600 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.common.save}
          </button>
        </div>
      )}
    </form>
  );
}

export function UpdateOwnCredentialsModal({
  open,
  onClose,
  onSavedEmail,
}: {
  open: boolean;
  onClose: () => void;
  onSavedEmail?: (updatedEmail: string) => void;
}) {
  const { t } = useLocale();
  const { session, company } = useAuth();
  const [submitting, setSubmitting] = useState(false);

  const currentEmail =
    (session?.accountType === "COMPANY_ACCOUNT"
      ? company?.accountEmail || session?.email
      : session?.email) || "";

  return (
    <Modal
      open={open}
      onClose={() => !submitting && onClose()}
      title={t.auth.updateOwnCredentialsTitle}
      subtitle={t.auth.updateOwnCredentialsSubtitle}
      size="md"
      footer={
        <>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            {t.common.cancel}
          </button>
          <button
            type="submit"
            form="own-credentials-modal-form"
            disabled={submitting}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.common.save}
          </button>
        </>
      }
    >
      {open && (
        <OwnCredentialsFormFields
          key={currentEmail}
          initialEmail={currentEmail}
          submitButtonFormId="own-credentials-modal-form"
          onSubmittingChange={setSubmitting}
          onSaved={(updatedEmail) => {
            onSavedEmail?.(updatedEmail);
            onClose();
          }}
        />
      )}
    </Modal>
  );
}

export function OwnCredentialsSectionCard({
  currentEmail,
  onEmailUpdated,
  onOpenModal,
}: {
  currentEmail: string;
  onEmailUpdated?: (nextEmail: string) => void;
  onOpenModal?: () => void;
}) {
  const { t } = useLocale();
  const [modalOpen, setModalOpen] = useState(false);

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-700">
            <KeyRound className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-base font-bold text-slate-900">
              {t.auth.updateOwnCredentialsTitle}
            </h3>
            <p className="mt-0.5 text-xs text-slate-500">
              {t.auth.updateOwnCredentialsSubtitle}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => {
            if (onOpenModal) {
              onOpenModal();
            } else {
              setModalOpen(true);
            }
          }}
          className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-xs hover:bg-indigo-700"
        >
          <KeyRound className="h-3.5 w-3.5" />
          <span>{t.auth.myCredentialsAction}</span>
        </button>
      </div>

      <div className="mt-4 flex flex-wrap items-center gap-6 border-t border-slate-100 pt-4 text-sm">
        <div>
          <p className="text-xs font-semibold uppercase text-slate-400">
            {t.auth.loginEmailLabel}
          </p>
          <p className="mt-0.5 font-medium text-slate-800">{currentEmail}</p>
        </div>
        <div>
          <p className="text-xs font-semibold uppercase text-slate-400">
            {t.auth.passwordLabel}
          </p>
          <p className="mt-0.5 font-mono text-sm tracking-widest text-slate-500">
            ••••••••••••
          </p>
        </div>
      </div>

      {!onOpenModal && (
        <UpdateOwnCredentialsModal
          open={modalOpen}
          onClose={() => setModalOpen(false)}
          onSavedEmail={onEmailUpdated}
        />
      )}
    </div>
  );
}
