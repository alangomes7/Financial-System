"use client";

import React, { useEffect, useState } from "react";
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

export function RegisterPaymentModal({
  target,
  onClose,
  onSuccess,
}: {
  target: PayableInstallmentTarget | null;
  onClose: () => void;
  onSuccess: () => void | Promise<void>;
}) {
  const { t } = useLocale();
  const toast = useToast();

  const [amount, setAmount] = useState("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentDate, setPaymentDate] = useState("");
  const [transactionReference, setTransactionReference] = useState("");
  const [notes, setNotes] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (target) {
      setAmount(Number(target.outstandingBalance).toFixed(2));
      setPaymentMethod("PIX");
      setPaymentDate("");
      setTransactionReference("");
      setNotes("");
      setFieldErrors({});
    }
  }, [target]);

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
      open={Boolean(target)}
      onClose={onClose}
      title={t.payments.registerPaymentTitle}
      subtitle={
        target
          ? `${target.customerName ? `${target.customerName} · ` : ""}${t.installments.installmentNumber}${target.installmentNumber} · ${t.payments.maxPayable}: ${formatCurrency(target.outstandingBalance)}`
          : undefined
      }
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
              max={target ? Number(target.outstandingBalance) : undefined}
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
