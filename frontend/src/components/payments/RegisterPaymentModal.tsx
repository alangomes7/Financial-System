"use client";

import React, { useState } from "react";
import { paymentsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency, toIsoInstantFromLocalInput } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { PaymentMethod } from "@/types/api";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";

export interface PayableInstallmentTarget {
  installmentId: string;
  installmentNumber: number;
  installmentLabel?: string;
  outstandingBalance: number;
  customerName?: string;
}

const PAYMENT_METHODS: PaymentMethod[] = [
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];

function RegisterPaymentModalInner({
  target,
  onClose,
  onSuccess,
}: {
  target: PayableInstallmentTarget;
  onClose: () => void;
  onSuccess: () => void | Promise<void>;
}) {
  const { t } = useLocale();
  const toast = useToast();

  const [amount, setAmount] = useState(() => Number(target.outstandingBalance).toFixed(2));
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentDate, setPaymentDate] = useState("");
  const [transactionReference, setTransactionReference] = useState("");
  const [notes, setNotes] = useState("");
  const [carryForward, setCarryForward] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const numericAmount = Number(amount);
  const expectedAmount = Number(target.outstandingBalance);
  const diff = Number.isFinite(numericAmount) && numericAmount > 0 ? numericAmount - expectedAmount : 0;
  const isOverpayment = diff > 0.005;
  const isUnderpayment = numericAmount > 0 && diff < -0.005;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!target) return;
    setSubmitting(true);
    setFieldErrors({});
    try {
      await paymentsApi.register(target.installmentId, {
        amount: Number(amount),
        paymentMethod,
        paymentDate: toIsoInstantFromLocalInput(paymentDate),
        transactionReference: transactionReference.trim() || null,
        notes: notes.trim() || null,
        carryForwardUnderpayment: isUnderpayment ? carryForward : false,
      });
      toast.success(t.payments.paymentRegisteredToast);
      onClose();
      await onSuccess();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={t.payments.registerPaymentTitle}
      subtitle={`${target.customerName ? `${target.customerName} · ` : ""}${target.installmentLabel ?? `${t.installments.installmentNumber}${target.installmentNumber}`} · ${t.reconciliation.expectedAmount}: ${formatCurrency(target.outstandingBalance)}`}
      footer={
        <>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            {t.common.cancel}
          </button>
          <button
            type="submit"
            form="register-payment-form"
            disabled={submitting}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.installments.registerPayment}
          </button>
        </>
      }
    >
      <form id="register-payment-form" onSubmit={handleSubmit} className="space-y-4">
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label={t.common.amount} error={fieldErrors.amount} required>
            <input
              type="number"
              step="0.01"
              min="0.01"
              required
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              className={`${inputClassName} tabular-nums`}
            />
          </FormField>

          <FormField
            label={t.payments.paymentMethod}
            error={fieldErrors.paymentMethod}
            required
          >
            <select
              value={paymentMethod}
              onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
              className={inputClassName}
            >
              {PAYMENT_METHODS.map((m) => (
                <option key={m} value={m}>
                  {t.enums.paymentMethod[m]}
                </option>
              ))}
            </select>
          </FormField>
        </div>

        {isOverpayment ? (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs text-emerald-900">
            <p className="font-semibold">{t.reconciliation.overpaymentTitle}</p>
            <p className="mt-0.5 text-emerald-800">
              {t.reconciliation.overpaymentHint.replace(
                "{amount}",
                formatCurrency(Math.abs(diff))
              )}
            </p>
          </div>
        ) : null}

        {isUnderpayment ? (
          <div className="space-y-2 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
            <div>
              <p className="font-semibold">{t.reconciliation.underpaymentTitle}</p>
              <p className="mt-0.5 text-amber-800">
                {t.reconciliation.underpaymentHint.replace(
                  "{amount}",
                  formatCurrency(Math.abs(diff))
                )}
              </p>
            </div>
            <label className="flex cursor-pointer items-center gap-2 font-medium text-amber-950">
              <input
                type="checkbox"
                checked={carryForward}
                onChange={(e) => setCarryForward(e.target.checked)}
                className="h-4 w-4 rounded border-amber-400 text-indigo-600 focus:ring-indigo-500"
              />
              <span>{t.reconciliation.carryForwardLabel}</span>
            </label>
          </div>
        ) : null}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label={t.payments.paymentDate} hint={t.common.optional}>
            <input
              type="datetime-local"
              value={paymentDate}
              onChange={(e) => setPaymentDate(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <FormField label={t.payments.transactionReference} hint={t.common.optional}>
            <input
              type="text"
              maxLength={150}
              value={transactionReference}
              onChange={(e) => setTransactionReference(e.target.value)}
              placeholder="E2E / NSU / Receipt"
              className={inputClassName}
            />
          </FormField>
        </div>

        <FormField label={t.common.notes} hint={t.common.optional}>
          <textarea
            rows={2}
            maxLength={2000}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            className={inputClassName}
          />
        </FormField>
      </form>
    </Modal>
  );
}

export function RegisterPaymentModal({
  target,
  onClose,
  onSuccess,
}: {
  target: PayableInstallmentTarget | null;
  onClose: () => void;
  onSuccess: () => void | Promise<void>;
}) {
  if (!target) return null;
  return (
    <RegisterPaymentModalInner
      key={`${target.installmentId}:${target.outstandingBalance}`}
      target={target}
      onClose={onClose}
      onSuccess={onSuccess}
    />
  );
}
