"use client";

import React, { useEffect, useMemo, useState } from "react";
import { AlertCircle, ArrowDownRight, CheckCircle2, Info, Layers } from "lucide-react";
import { paymentsApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  centsToApiNumber,
  decimalToCents,
  formatBrlFromCents,
} from "@/lib/currency";
import {
  computePaymentAllocationPreview,
  type InstallmentAllocationSnapshot,
  type PaymentAllocationStrategy,
  type RemainingBalanceStrategy,
} from "@/lib/payment-allocation";
import { formatDate, toIsoInstantFromLocalInput } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { PaymentMethod, ReservationResponse } from "@/types/api";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { CurrencyInput } from "@/components/ui/CurrencyInput";

export interface PayableInstallmentTarget {
  /** Direct reservation object when opened from reservation/sale detail page. */
  reservation?: ReservationResponse;
  /** Sale/reservation ID used to fetch full installment context when `reservation` is not provided. */
  saleId?: string;
  installmentId?: string;
  installmentNumber?: number;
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
  const { locale, t } = useLocale();
  const toast = useToast();

  const [loadedReservation, setLoadedReservation] = useState<ReservationResponse | null>(
    target.reservation ?? null
  );
  const [loadingContext, setLoadingContext] = useState(
    Boolean(!target.reservation && target.saleId)
  );

  const [selectedInstallmentId, setSelectedInstallmentId] = useState<string>(
    target.installmentId ?? ""
  );
  const [amountCents, setAmountCents] = useState<number | null>(() => {
    const initial = decimalToCents(target.outstandingBalance);
    return initial > 0 ? initial : null;
  });
  const [allocationStrategy, setAllocationStrategy] =
    useState<PaymentAllocationStrategy | null>(null);
  const [remainingBalanceStrategy, setRemainingBalanceStrategy] =
    useState<RemainingBalanceStrategy>("KEEP_ON_INSTALLMENT");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentDate, setPaymentDate] = useState("");
  const [transactionReference, setTransactionReference] = useState("");
  const [notes, setNotes] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (target.reservation || !target.saleId) return;
    let active = true;
    reservationsApi
      .getById(target.saleId)
      .then((res) => {
        if (!active) return;
        setLoadedReservation(res);
      })
      .catch(() => {
        // Fallback smoothly to single-installment context if fetch fails
      })
      .finally(() => {
        if (active) setLoadingContext(false);
      });
    return () => {
      active = false;
    };
  }, [target.reservation, target.saleId]);

  const activeReservation = target.reservation ?? loadedReservation;

  const installmentSnapshots = useMemo<InstallmentAllocationSnapshot[]>(() => {
    if (activeReservation?.installments && activeReservation.installments.length > 0) {
      return activeReservation.installments.map((inst) => ({
        id: inst.id,
        installmentNumber: inst.installmentNumber,
        dueDate: inst.dueDate ?? null,
        currentAmountCents: decimalToCents(inst.amount),
        paidAmountCents: decimalToCents(inst.paidAmount),
      }));
    }
    if (target.installmentId) {
      const remCents = decimalToCents(target.outstandingBalance);
      return [
        {
          id: target.installmentId,
          installmentNumber: target.installmentNumber ?? 1,
          dueDate: null,
          currentAmountCents: remCents,
          paidAmountCents: 0,
        },
      ];
    }
    return [];
  }, [activeReservation, target.installmentId, target.installmentNumber, target.outstandingBalance]);

  const totalSaleCents = activeReservation
    ? decimalToCents(activeReservation.totalAmount)
    : decimalToCents(target.outstandingBalance);
  const totalConfirmedPaidCents = activeReservation
    ? decimalToCents(activeReservation.paidAmount)
    : 0;

  const preview = useMemo(
    () =>
      computePaymentAllocationPreview({
        totalSaleCents,
        totalConfirmedPaidCents,
        installments: installmentSnapshots,
        targetInstallmentId: selectedInstallmentId || null,
        paymentAmountCents: amountCents,
        allocationStrategy,
        remainingBalanceStrategy,
      }),
    [
      totalSaleCents,
      totalConfirmedPaidCents,
      installmentSnapshots,
      selectedInstallmentId,
      amountCents,
      allocationStrategy,
      remainingBalanceStrategy,
    ]
  );

  const openInstallments = useMemo(
    () =>
      installmentSnapshots.filter(
        (i) => i.currentAmountCents - i.paidAmountCents > 0
      ),
    [installmentSnapshots]
  );

  const handleInstallmentChange = (nextId: string) => {
    setSelectedInstallmentId(nextId);
    setAllocationStrategy(null);
    setRemainingBalanceStrategy("KEEP_ON_INSTALLMENT");
    if (nextId) {
      const chosen = installmentSnapshots.find((i) => i.id === nextId);
      if (chosen) {
        const rem = Math.max(0, chosen.currentAmountCents - chosen.paidAmountCents);
        setAmountCents(rem > 0 ? rem : null);
      }
    }
  };

  const handleAmountChange = (nextCents: number | null) => {
    setAmountCents(nextCents);
    if (fieldErrors.amount) {
      setFieldErrors((prev) => ({ ...prev, amount: "" }));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!preview.canSubmit || amountCents === null || amountCents <= 0) {
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    try {
      const payloadBase = {
        amount: centsToApiNumber(amountCents),
        paymentMethod,
        paymentDate: toIsoInstantFromLocalInput(paymentDate),
        transactionReference: transactionReference.trim() || null,
        notes: notes.trim() || null,
        allocationStrategy:
          preview.scenario === "EXCEEDS_CURRENT_INSTALLMENT"
            ? allocationStrategy
            : null,
        remainingBalanceStrategy:
          preview.scenario === "PARTIAL"
            ? preview.effectiveRemainingBalanceStrategy
            : null,
      };

      if (activeReservation) {
        await reservationsApi.recordPayment(activeReservation.id, {
          ...payloadBase,
          reservationInstallmentId:
            selectedInstallmentId || preview.currentInstallmentId || null,
        });
      } else if (target.installmentId) {
        await paymentsApi.register(target.installmentId, payloadBase);
      } else {
        throw new Error(t.common.unexpectedError);
      }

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

  const displayCustomerName = target.customerName ?? activeReservation?.customerName;
  const installmentTitle =
    preview.currentInstallmentNumber != null
      ? `${t.installments.installmentNumber}${preview.currentInstallmentNumber}`
      : target.installmentLabel;

  const statusLabel = (st: "PAID" | "PARTIALLY_PAID" | "PENDING") => {
    return t.enums.installmentStatus[st];
  };

  const statusToneClass = (st: "PAID" | "PARTIALLY_PAID" | "PENDING") => {
    if (st === "PAID") return "bg-emerald-100 text-emerald-800";
    if (st === "PARTIALLY_PAID") return "bg-amber-100 text-amber-800";
    return "bg-slate-100 text-slate-700";
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={t.payments.registerPaymentTitle}
      subtitle={`${displayCustomerName ? `${displayCustomerName} · ` : ""}${installmentTitle ? `${installmentTitle} · ` : ""}${t.reconciliation.maxAllowedPayment}: ${formatBrlFromCents(preview.totalOutstandingBeforeCents)}`}
      size="lg"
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
            disabled={submitting || !preview.canSubmit}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.installments.registerPayment}
          </button>
        </>
      }
    >
      <form id="register-payment-form" onSubmit={(e) => void handleSubmit(e)} className="space-y-4">
        {loadingContext && (
          <p className="rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-500">
            {t.reconciliation.loadingSaleContext}
          </p>
        )}

        {/* Balance summary cards */}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
              {t.reconciliation.totalOutstandingBalance}
            </p>
            <p className="tabular-nums mt-0.5 text-base font-bold text-slate-900">
              {formatBrlFromCents(preview.totalOutstandingBeforeCents)}
            </p>
          </div>
          {installmentSnapshots.length > 0 && (
            <>
              <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  {t.reconciliation.currentInstallmentAmount}
                </p>
                <p className="tabular-nums mt-0.5 text-base font-bold text-slate-900">
                  {formatBrlFromCents(preview.currentInstallmentAmountCents)}
                </p>
              </div>
              <div className="rounded-xl border border-indigo-200 bg-indigo-50/60 p-3">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-indigo-700">
                  {t.reconciliation.currentInstallmentBalance}
                </p>
                <p className="tabular-nums mt-0.5 text-base font-bold text-indigo-900">
                  {formatBrlFromCents(preview.currentInstallmentRemainingCents)}
                </p>
              </div>
            </>
          )}
        </div>

        {/* Optional target installment switcher */}
        {openInstallments.length > 1 && (
          <FormField label={t.reconciliation.targetInstallmentLabel}>
            <select
              value={selectedInstallmentId || preview.currentInstallmentId || ""}
              onChange={(e) => handleInstallmentChange(e.target.value)}
              className={inputClassName}
            >
              {openInstallments.map((inst) => {
                const rem = inst.currentAmountCents - inst.paidAmountCents;
                return (
                  <option key={inst.id} value={inst.id}>
                    {t.installments.installmentNumber}
                    {inst.installmentNumber}/{installmentSnapshots.length}
                    {inst.dueDate ? ` · ${formatDate(inst.dueDate, locale)}` : ""} —{" "}
                    {formatBrlFromCents(rem)}
                  </option>
                );
              })}
            </select>
          </FormField>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <div className="mb-1.5 flex items-center justify-between gap-2">
              <label className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.common.amount} <span className="text-rose-500">*</span>
              </label>
              <div className="flex items-center gap-2 text-[11px]">
                {installmentSnapshots.length > 0 &&
                  preview.currentInstallmentRemainingCents > 0 &&
                  preview.currentInstallmentRemainingCents <
                    preview.totalOutstandingBeforeCents && (
                    <button
                      type="button"
                      onClick={() =>
                        handleAmountChange(preview.currentInstallmentRemainingCents)
                      }
                      className="font-semibold text-indigo-600 hover:underline"
                    >
                      {t.reconciliation.fillInstallmentAmount}
                    </button>
                  )}
                {preview.totalOutstandingBeforeCents > 0 && (
                  <button
                    type="button"
                    onClick={() =>
                      handleAmountChange(preview.totalOutstandingBeforeCents)
                    }
                    className="font-semibold text-emerald-700 hover:underline"
                  >
                    {t.reconciliation.fillFullRemaining}
                  </button>
                )}
              </div>
            </div>
            <CurrencyInput
              valueCents={amountCents}
              onChangeCents={handleAmountChange}
              required
              aria-invalid={
                preview.scenario === "EXCEEDS_TOTAL_OUTSTANDING" ||
                Boolean(fieldErrors.amount)
              }
            />
            {fieldErrors.amount && (
              <p className="mt-1 text-xs font-medium text-rose-600">{fieldErrors.amount}</p>
            )}
          </div>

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

        {/* Dynamic Scenario Alerts & Strategy Selectors */}
        {preview.scenario === "FULLY_PAID" && (
          <div className="flex items-start gap-2.5 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-900">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
            <div>
              <p className="font-semibold">{t.reconciliation.scenarioFullyPaidTitle}</p>
              <p className="mt-0.5 text-rose-800">{t.reconciliation.scenarioFullyPaidHint}</p>
            </div>
          </div>
        )}

        {preview.scenario === "EXCEEDS_TOTAL_OUTSTANDING" && (
          <div className="flex items-start gap-2.5 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-900">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
            <div>
              <p className="font-semibold">{t.reconciliation.scenarioExceedsTotalTitle}</p>
              <p className="mt-0.5 text-rose-800">
                {t.reconciliation.scenarioExceedsTotalHint
                  .replace("{amount}", formatBrlFromCents(preview.differenceCents))
                  .replace("{max}", formatBrlFromCents(preview.totalOutstandingBeforeCents))}
              </p>
            </div>
          </div>
        )}

        {preview.scenario === "EXACT" && (
          <div className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs text-emerald-900">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <div>
              <p className="font-semibold">{t.reconciliation.scenarioExactTitle}</p>
              <p className="mt-0.5 text-emerald-800">{t.reconciliation.scenarioExactHint}</p>
            </div>
          </div>
        )}

        {preview.scenario === "EXCEEDS_CURRENT_INSTALLMENT" && (
          <div className="space-y-3 rounded-xl border border-indigo-200 bg-indigo-50/60 p-3.5 text-xs text-indigo-950">
            <div className="flex items-start gap-2">
              <Layers className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
              <div>
                <p className="font-semibold">{t.reconciliation.scenarioExceedsCurrentTitle}</p>
                <p className="mt-0.5 text-indigo-800">
                  {t.reconciliation.scenarioExceedsCurrentHint.replace(
                    "{amount}",
                    formatBrlFromCents(preview.differenceCents)
                  )}
                </p>
              </div>
            </div>

            <div className="space-y-1.5">
              <p className="text-[11px] font-bold uppercase tracking-wider text-indigo-900">
                {t.reconciliation.allocationStrategyLabel} *
              </p>
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                <button
                  type="button"
                  onClick={() => setAllocationStrategy("PROGRESSIVE")}
                  className={`rounded-xl border p-2.5 text-left transition ${
                    allocationStrategy === "PROGRESSIVE"
                      ? "border-indigo-600 bg-white ring-2 ring-indigo-500/20"
                      : "border-indigo-200 bg-white/70 hover:bg-white"
                  }`}
                >
                  <p className="font-semibold text-slate-900">
                    {t.reconciliation.strategyProgressiveTitle}
                  </p>
                  <p className="mt-0.5 text-[11px] text-slate-600">
                    {t.reconciliation.strategyProgressiveDesc}
                  </p>
                </button>
                <button
                  type="button"
                  onClick={() => setAllocationStrategy("REGRESSIVE")}
                  className={`rounded-xl border p-2.5 text-left transition ${
                    allocationStrategy === "REGRESSIVE"
                      ? "border-indigo-600 bg-white ring-2 ring-indigo-500/20"
                      : "border-indigo-200 bg-white/70 hover:bg-white"
                  }`}
                >
                  <p className="font-semibold text-slate-900">
                    {t.reconciliation.strategyRegressiveTitle}
                  </p>
                  <p className="mt-0.5 text-[11px] text-slate-600">
                    {t.reconciliation.strategyRegressiveDesc}
                  </p>
                </button>
              </div>
              {!allocationStrategy && (
                <p className="text-[11px] font-medium text-amber-800">
                  {t.reconciliation.allocationStrategyRequired}
                </p>
              )}
            </div>
          </div>
        )}

        {preview.scenario === "PARTIAL" && (
          <div className="space-y-3 rounded-xl border border-amber-200 bg-amber-50/70 p-3.5 text-xs text-amber-950">
            <div className="flex items-start gap-2">
              <ArrowDownRight className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
              <div>
                <p className="font-semibold">{t.reconciliation.scenarioPartialTitle}</p>
                <p className="mt-0.5 text-amber-800">
                  {t.reconciliation.scenarioPartialHint.replace(
                    "{amount}",
                    formatBrlFromCents(Math.abs(preview.differenceCents))
                  )}
                </p>
              </div>
            </div>

            {preview.canRedistributeRemaining && (
              <div className="space-y-1.5">
                <p className="text-[11px] font-bold uppercase tracking-wider text-amber-900">
                  {t.reconciliation.remainingStrategyLabel}
                </p>
                <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                  {(
                    [
                      {
                        value: "KEEP_ON_INSTALLMENT",
                        title: t.reconciliation.remainingKeepTitle,
                        desc: t.reconciliation.remainingKeepDesc,
                      },
                      {
                        value: "NEXT_INSTALLMENT",
                        title: t.reconciliation.remainingNextTitle,
                        desc: t.reconciliation.remainingNextDesc,
                      },
                      {
                        value: "FINAL_INSTALLMENTS",
                        title: t.reconciliation.remainingFinalTitle,
                        desc: t.reconciliation.remainingFinalDesc,
                      },
                    ] as const
                  ).map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => setRemainingBalanceStrategy(opt.value)}
                      className={`rounded-xl border p-2.5 text-left transition ${
                        remainingBalanceStrategy === opt.value
                          ? "border-amber-600 bg-white ring-2 ring-amber-500/20"
                          : "border-amber-200 bg-white/70 hover:bg-white"
                      }`}
                    >
                      <p className="font-semibold text-slate-900">{opt.title}</p>
                      <p className="mt-0.5 text-[11px] text-slate-600">{opt.desc}</p>
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {/* Live Allocation Preview Table */}
        {preview.rows.length > 0 &&
          (preview.scenario !== "EXCEEDS_CURRENT_INSTALLMENT" || allocationStrategy) && (
            <div className="overflow-hidden rounded-xl border border-slate-200 bg-white">
              <div className="flex items-center gap-2 border-b border-slate-200 bg-slate-50 px-3.5 py-2">
                <Info className="h-3.5 w-3.5 text-indigo-600" />
                <span className="text-xs font-bold uppercase tracking-wider text-slate-700">
                  {t.reconciliation.previewTitle}
                </span>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-100 bg-slate-50/50 text-[11px] uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2">{t.reconciliation.previewInstallment}</th>
                      <th className="px-3 py-2 text-right">
                        {t.reconciliation.previewPreviousAmount}
                      </th>
                      <th className="px-3 py-2 text-right">
                        {t.reconciliation.previewNewAmount}
                      </th>
                      <th className="px-3 py-2 text-right">
                        {t.reconciliation.previewAllocated}
                      </th>
                      <th className="px-3 py-2 text-right">
                        {t.reconciliation.previewNewRemaining}
                      </th>
                      <th className="px-3 py-2">{t.reconciliation.previewStatus}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {preview.rows.map((row) => (
                      <tr key={row.installmentId}>
                        <td className="px-3 py-2 font-semibold text-slate-900">
                          {t.installments.installmentNumber}
                          {row.installmentNumber}
                          {row.dueDate ? (
                            <span className="ml-1.5 font-normal text-slate-500">
                              {formatDate(row.dueDate, locale)}
                            </span>
                          ) : null}
                        </td>
                        <td className="tabular-nums px-3 py-2 text-right text-slate-600">
                          {formatBrlFromCents(row.previousAmountCents)}
                        </td>
                        <td className="tabular-nums px-3 py-2 text-right font-medium text-slate-900">
                          {formatBrlFromCents(row.newAmountCents)}
                          {row.balanceDeltaCents !== 0 && (
                            <span
                              className={`ml-1 text-[10px] font-semibold ${
                                row.balanceDeltaCents > 0
                                  ? "text-amber-700"
                                  : "text-emerald-700"
                              }`}
                            >
                              ({row.balanceDeltaCents > 0 ? "+" : ""}
                              {formatBrlFromCents(row.balanceDeltaCents)})
                            </span>
                          )}
                        </td>
                        <td className="tabular-nums px-3 py-2 text-right font-semibold text-emerald-700">
                          {row.allocatedCents > 0
                            ? formatBrlFromCents(row.allocatedCents)
                            : "—"}
                        </td>
                        <td className="tabular-nums px-3 py-2 text-right font-bold text-slate-900">
                          {formatBrlFromCents(row.newRemainingCents)}
                        </td>
                        <td className="px-3 py-2">
                          <span
                            className={`inline-flex rounded-full px-2 py-0.5 text-[10px] font-semibold ${statusToneClass(
                              row.resultingStatus
                            )}`}
                          >
                            {statusLabel(row.resultingStatus)}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50/70 px-3.5 py-2 text-[11px] text-slate-700">
                <span>
                  {t.reconciliation.previewInvariantLabel}:{" "}
                  <strong className="tabular-nums text-slate-900">
                    {formatBrlFromCents(preview.totalSaleCents)}
                  </strong>
                </span>
                <span>
                  {t.reconciliation.previewSummaryPaidAfter}:{" "}
                  <strong className="tabular-nums text-emerald-700">
                    {formatBrlFromCents(preview.totalPaidAfterCents)}
                  </strong>
                </span>
                <span>
                  {t.reconciliation.previewSummaryOutstandingAfter}:{" "}
                  <strong className="tabular-nums text-slate-900">
                    {formatBrlFromCents(preview.totalOutstandingAfterCents)}
                  </strong>
                </span>
              </div>
            </div>
          )}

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
  const key = `${target.reservation?.id ?? target.saleId ?? ""}:${target.installmentId ?? ""}:${target.outstandingBalance}`;
  return (
    <RegisterPaymentModalInner
      key={key}
      target={target}
      onClose={onClose}
      onSuccess={onSuccess}
    />
  );
}
