"use client";

import React from "react";
import {
  AlertTriangle,
  Calendar,
  CheckCircle2,
  Info,
  Lock,
  Plus,
  RotateCcw,
  Sparkles,
  Trash2,
} from "lucide-react";
import { CurrencyInput } from "@/components/ui/CurrencyInput";
import { centsToDecimalString, decimalToCents, parseBrlToCents } from "@/lib/currency";
import { formatCurrency, formatDate } from "@/lib/format";
import {
  calculateFlexibleInstallmentSchedule,
  calculateMonthlyDueDate,
  clampPaymentDay,
  extractDayOfMonth,
  MAX_PAYMENT_DAY,
  MIN_PAYMENT_DAY,
  resizeFlexibleInstallmentDrafts,
  wasDueDateAdjustedForShortMonth,
  type FlexibleInstallmentDraft,
  type FlexibleScheduleCalculationResult,
  type HistoricalInstallmentItem,
  type InstallmentConfigurationMode,
} from "@/lib/installment-schedule";
import { useLocale } from "@/lib/i18n";

export interface InstallmentScheduleConfiguratorProps {
  totalAmount: number;
  mode: InstallmentConfigurationMode;
  onModeChange: (nextMode: InstallmentConfigurationMode) => void;
  installmentCount: string;
  onInstallmentCountChange: (nextCount: string) => void;
  firstDueDate: string;
  onFirstDueDateChange: (nextDate: string) => void;
  paymentDay: string;
  onPaymentDayChange: (nextDay: string) => void;
  drafts: FlexibleInstallmentDraft[];
  onDraftsChange: (nextDrafts: FlexibleInstallmentDraft[]) => void;
  calculation?: FlexibleScheduleCalculationResult;
  isReconfiguration?: boolean;
  totalSaleAmount?: number;
  totalRecordedPayments?: number;
  preservedInstallments?: HistoricalInstallmentItem[];
  finalInstallmentRounding?: boolean;
  recordedDownPaymentAmount?: number;
}

export function InstallmentScheduleConfigurator({
  totalAmount,
  mode,
  onModeChange,
  installmentCount,
  onInstallmentCountChange,
  firstDueDate,
  onFirstDueDateChange,
  paymentDay,
  onPaymentDayChange,
  drafts,
  onDraftsChange,
  calculation: providedCalculation,
  isReconfiguration = false,
  totalSaleAmount,
  totalRecordedPayments = 0,
  preservedInstallments = [],
  finalInstallmentRounding = false,
  recordedDownPaymentAmount = 0,
}: InstallmentScheduleConfiguratorProps) {
  const { locale, t } = useLocale();

  const preservedCount = preservedInstallments.length;
  const paidRecorded = Math.max(0, Number(totalRecordedPayments || 0));
  const saleTotalDisplay =
    totalSaleAmount != null ? Number(totalSaleAmount) : Number(totalAmount || 0) + paidRecorded;
  const showReconfigMode =
    isReconfiguration || preservedCount > 0 || paidRecorded > 0;
  const effectiveFinalRounding = finalInstallmentRounding || showReconfigMode;

  const numericCount = Math.max(
    1,
    Math.min(120, Number.parseInt(installmentCount || "1", 10) || 1)
  );
  const numericDay = clampPaymentDay(Number(paymentDay) || 15);

  const calc =
    providedCalculation ??
    calculateFlexibleInstallmentSchedule({
      mode,
      totalAmount,
      installmentCount: mode === "EQUAL" ? numericCount : drafts.length || numericCount,
      drafts,
      firstDueDate,
      paymentDay: numericDay,
      finalInstallmentRounding: effectiveFinalRounding,
    });

  const handleCountInput = (rawVal: string) => {
    onInstallmentCountChange(rawVal);
    const parsed = Number.parseInt(rawVal, 10);
    if (Number.isInteger(parsed) && parsed >= 1 && parsed <= 120) {
      if (mode === "CUSTOM") {
        // Check if shrinking would cut off an installment that has confirmed payments
        if (parsed < drafts.length) {
          const wouldDropPaid = drafts
            .slice(parsed)
            .some((d) => Number(d.paidAmount ?? 0) > 0);
          if (wouldDropPaid) {
            return;
          }
        }
        onDraftsChange(
          resizeFlexibleInstallmentDrafts(drafts, parsed, firstDueDate, numericDay)
        );
      }
    }
  };

  const handleSwitchMode = (target: InstallmentConfigurationMode) => {
    if (target === mode) return;
    if (target === "CUSTOM") {
      // Seed custom drafts from current equal count while keeping any existing drafts intact
      const resized = resizeFlexibleInstallmentDrafts(
        drafts,
        numericCount,
        firstDueDate,
        numericDay
      );
      onDraftsChange(resized);
      onInstallmentCountChange(String(resized.length));
    } else {
      onInstallmentCountChange(String(Math.max(1, drafts.length || numericCount)));
    }
    onModeChange(target);
  };

  const handleAmountChange = (index: number, nextCents: number | null) => {
    const next = drafts.map((d, idx) =>
      idx === index
        ? {
            ...d,
            manualAmount: true,
            amountInput: nextCents !== null ? centsToDecimalString(nextCents) : "",
          }
        : d
    );
    onDraftsChange(next);
  };

  const handleToggleManual = (index: number) => {
    const currentCalcRow = calc.installments[index];
    const next = drafts.map((d, idx) => {
      if (idx !== index) return d;
      if (d.manualAmount) {
        return {
          ...d,
          manualAmount: false,
          amountInput: "",
        };
      }
      return {
        ...d,
        manualAmount: true,
        amountInput: currentCalcRow ? currentCalcRow.amount.toFixed(2) : d.amountInput,
      };
    });
    onDraftsChange(next);
  };

  const handleReturnAllToAuto = () => {
    onDraftsChange(
      drafts.map((d) => ({
        ...d,
        manualAmount: false,
        amountInput: "",
      }))
    );
  };

  const handleApplyMonthlyDates = () => {
    if (!firstDueDate) return;
    onDraftsChange(
      drafts.map((d, idx) => ({
        ...d,
        dueDate: calculateMonthlyDueDate(firstDueDate, idx, numericDay),
      }))
    );
  };

  const handleDueDateChange = (index: number, nextDate: string) => {
    onDraftsChange(
      drafts.map((d, idx) => (idx === index ? { ...d, dueDate: nextDate } : d))
    );
  };

  const handleDescriptionChange = (index: number, nextDesc: string) => {
    onDraftsChange(
      drafts.map((d, idx) => (idx === index ? { ...d, description: nextDesc } : d))
    );
  };

  const handleRemoveRow = (index: number) => {
    if (drafts.length <= 1) return;
    const target = drafts[index];
    if (Number(target?.paidAmount ?? 0) > 0) return;
    const next = drafts.filter((_, idx) => idx !== index);
    onDraftsChange(next);
    onInstallmentCountChange(String(next.length));
  };

  const handleAddRow = () => {
    if (drafts.length >= 120) return;
    const nextIdx = drafts.length;
    const autoDate = firstDueDate
      ? calculateMonthlyDueDate(firstDueDate, nextIdx, numericDay)
      : "";
    const next: FlexibleInstallmentDraft[] = [
      ...drafts,
      {
        id: null,
        key: `inst-${nextIdx + 1}-${Date.now()}`,
        manualAmount: false,
        amountInput: "",
        dueDate: autoDate,
        description: "",
        paidAmount: 0,
      },
    ];
    onDraftsChange(next);
    onInstallmentCountChange(String(next.length));
  };

  const statusBadge =
    calc.status === "BALANCED" && calc.valid ? (
      <span className="inline-flex items-center gap-1 rounded-full bg-emerald-100 px-2.5 py-1 text-xs font-semibold text-emerald-800">
        <CheckCircle2 className="h-3.5 w-3.5" />
        <span>{t.reservations.scheduleStatusBalanced}</span>
      </span>
    ) : calc.status === "EXCEEDING" ? (
      <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2.5 py-1 text-xs font-semibold text-rose-800">
        <AlertTriangle className="h-3.5 w-3.5" />
        <span>{t.reservations.scheduleStatusExceeding}</span>
      </span>
    ) : (
      <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800">
        <AlertTriangle className="h-3.5 w-3.5" />
        <span>{t.reservations.scheduleStatusIncomplete}</span>
      </span>
    );

  return (
    <div className="space-y-4">
      {showReconfigMode && (
        <div className="space-y-3">
          <div className="flex items-start gap-2.5 rounded-xl border border-indigo-200 bg-indigo-50/70 px-3.5 py-2.5 text-xs text-indigo-900">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
            <p className="leading-relaxed">{t.reservations.reconfigPreservationNotice}</p>
          </div>

          <div className="grid grid-cols-1 gap-2.5 text-xs sm:grid-cols-3">
            <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2.5">
              <p className="text-[11px] text-slate-500">{t.reservations.summarySaleTotal}</p>
              <p className="tabular-nums mt-0.5 text-sm font-bold text-slate-900">
                {formatCurrency(saleTotalDisplay)}
              </p>
            </div>
            <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 px-3 py-2.5">
              <p className="text-[11px] text-emerald-800">
                {t.reservations.reconfigPreservedPaidTotal}
              </p>
              <p className="tabular-nums mt-0.5 text-sm font-bold text-emerald-900">
                {formatCurrency(paidRecorded)}
              </p>
              {recordedDownPaymentAmount > 0 && (
                <p className="mt-0.5 text-[10px] font-semibold text-emerald-700">
                  {t.reservations.downPaymentRecordedLabel}:{" "}
                  {formatCurrency(recordedDownPaymentAmount)}
                </p>
              )}
            </div>
            <div className="rounded-xl border border-indigo-200 bg-indigo-50/70 px-3 py-2.5">
              <p className="text-[11px] text-indigo-800">
                {t.reservations.reconfigOutstandingAvailableLabel}
              </p>
              <p className="tabular-nums mt-0.5 text-sm font-bold text-indigo-900">
                {formatCurrency(totalAmount)}
              </p>
            </div>
          </div>

          {preservedCount > 0 && (
            <div className="rounded-xl border border-slate-200 bg-white">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 bg-slate-50 px-3.5 py-2.5">
                <div className="flex items-center gap-1.5">
                  <Lock className="h-3.5 w-3.5 text-slate-600" />
                  <span className="text-xs font-bold uppercase tracking-wider text-slate-700">
                    {t.reservations.reconfigPreservedSectionTitle} ({preservedCount})
                  </span>
                </div>
                <span className="inline-flex items-center gap-1 rounded-full bg-slate-200/80 px-2 py-0.5 text-[10px] font-semibold text-slate-700">
                  {t.reservations.reconfigReadOnlyBadge}
                </span>
              </div>
              <div className="max-h-52 overflow-auto">
                <table className="w-full min-w-[560px] text-left text-xs">
                  <thead className="border-b border-slate-100 bg-slate-50/60 text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2">#</th>
                      <th className="px-3 py-2">{t.common.status}</th>
                      <th className="px-3 py-2">{t.installments.dueDate}</th>
                      <th className="px-3 py-2 text-right">
                        {t.reservations.reconfigOriginalAmountLabel}
                      </th>
                      <th className="px-3 py-2 text-right">
                        {t.reservations.reconfigPaidPreservedLabel}
                      </th>
                      <th className="px-3 py-2 text-right">
                        {t.reservations.reconfigRedistributedBalance}
                      </th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {preservedInstallments.map((item, idx) => {
                      const isFull = item.kind === "FULLY_PAID";
                      return (
                        <tr
                          key={item.id}
                          className={isFull ? "bg-emerald-50/30" : "bg-amber-50/30"}
                        >
                          <td className="tabular-nums px-3 py-2 font-bold text-slate-800">
                            {idx + 1}
                          </td>
                          <td className="px-3 py-2">
                            {isFull ? (
                              <span className="inline-flex items-center gap-1 rounded-md bg-emerald-100 px-2 py-0.5 text-[10px] font-semibold text-emerald-800">
                                <Lock className="h-3 w-3" />
                                <span>{t.reservations.reconfigFullyPaidLockedBadge}</span>
                              </span>
                            ) : (
                              <span className="inline-flex items-center gap-1 rounded-md bg-amber-100 px-2 py-0.5 text-[10px] font-semibold text-amber-800">
                                <Lock className="h-3 w-3" />
                                <span>{t.reservations.reconfigPartiallyPaidBadge}</span>
                              </span>
                            )}
                          </td>
                          <td className="px-3 py-2 text-slate-700">
                            {item.dueDate ? formatDate(item.dueDate, locale) : "—"}
                          </td>
                          <td className="tabular-nums px-3 py-2 text-right text-slate-700">
                            {formatCurrency(item.originalAmount)}
                          </td>
                          <td className="tabular-nums px-3 py-2 text-right font-semibold text-emerald-700">
                            {formatCurrency(item.paidAmount)}
                          </td>
                          <td
                            className={`tabular-nums px-3 py-2 text-right font-semibold ${
                              isFull ? "text-slate-400" : "text-amber-700"
                            }`}
                          >
                            {formatCurrency(isFull ? 0 : item.outstandingBalance)}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 pt-3">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-700">
              {t.reservations.reconfigNewScheduleSectionTitle}
            </span>
            <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-semibold text-indigo-700">
              {t.reservations.reconfigOutstandingAvailableLabel}:{" "}
              {formatCurrency(totalAmount)}
            </span>
          </div>
        </div>
      )}

      {/* Mode Switcher */}
      <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
        <button
          type="button"
          onClick={() => handleSwitchMode("EQUAL")}
          className={`flex flex-col items-start rounded-xl border p-3 text-left transition ${
            mode === "EQUAL"
              ? "border-indigo-500 bg-indigo-50/70 ring-1 ring-indigo-500"
              : "border-slate-200 bg-white hover:bg-slate-50"
          }`}
        >
          <span className="text-xs font-bold text-slate-900">
            {t.reservations.modeEqual}
          </span>
          <span className="mt-0.5 text-[11px] text-slate-600">
            {t.reservations.modeEqualDesc}
          </span>
        </button>

        <button
          type="button"
          onClick={() => handleSwitchMode("CUSTOM")}
          className={`flex flex-col items-start rounded-xl border p-3 text-left transition ${
            mode === "CUSTOM"
              ? "border-indigo-500 bg-indigo-50/70 ring-1 ring-indigo-500"
              : "border-slate-200 bg-white hover:bg-slate-50"
          }`}
        >
          <span className="text-xs font-bold text-slate-900">
            {t.reservations.modeCustom}
          </span>
          <span className="mt-0.5 text-[11px] text-slate-600">
            {t.reservations.modeCustomDesc}
          </span>
        </button>
      </div>

      {/* Count & Date Anchor Controls */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <div>
          <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
            {showReconfigMode
              ? t.reservations.reconfigNewInstallmentCount
              : finalInstallmentRounding
                ? t.reservations.installmentQuantityLabel
                : t.reservations.installmentCount}{" "}
            *
          </label>
          <input
            type="number"
            min={1}
            max={120}
            step={1}
            value={installmentCount}
            onChange={(e) => handleCountInput(e.target.value)}
            className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
          />
        </div>
        <div>
          <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
            {t.reservations.firstDueDateOptional}
          </label>
          <input
            type="date"
            value={firstDueDate}
            onChange={(e) => {
              const nextDate = e.target.value;
              const hadFirstDueDate = Boolean(firstDueDate);
              onFirstDueDateChange(nextDate);
              let effectiveDay = numericDay;
              if (!hadFirstDueDate) {
                const day = extractDayOfMonth(nextDate);
                if (day !== null && day >= MIN_PAYMENT_DAY && day <= MAX_PAYMENT_DAY) {
                  effectiveDay = day;
                  onPaymentDayChange(String(day));
                }
              }
              if (mode === "CUSTOM" && nextDate) {
                onDraftsChange(
                  drafts.map((d, idx) => ({
                    ...d,
                    dueDate:
                      idx === 0
                        ? nextDate
                        : calculateMonthlyDueDate(nextDate, idx, effectiveDay),
                  }))
                );
              }
            }}
            className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
          />
        </div>
        <div>
          <label
            htmlFor="installment-payment-day"
            className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600"
          >
            {t.reservations.paymentDayOptional}
          </label>
          <select
            id="installment-payment-day"
            value={paymentDay}
            onChange={(e) => {
              const nextVal = e.target.value;
              onPaymentDayChange(nextVal);
              const nextDay = clampPaymentDay(Number(nextVal) || numericDay);
              if (mode === "CUSTOM" && firstDueDate) {
                onDraftsChange(
                  drafts.map((d, idx) =>
                    idx === 0
                      ? d
                      : {
                          ...d,
                          dueDate: calculateMonthlyDueDate(firstDueDate, idx, nextDay),
                        }
                  )
                );
              }
            }}
            className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
          >
            {Array.from(
              { length: MAX_PAYMENT_DAY - MIN_PAYMENT_DAY + 1 },
              (_, i) => MIN_PAYMENT_DAY + i
            ).map((d) => (
              <option key={d} value={String(d)}>
                {String(d).padStart(2, "0")}
              </option>
            ))}
          </select>
        </div>
      </div>

      <p className="text-xs text-slate-500">{t.sales.paymentDayHint}</p>

      {/* Custom Mode Quick Actions */}
      {mode === "CUSTOM" && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleAddRow}
              className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-50"
            >
              <Plus className="h-3.5 w-3.5" />
              <span>{t.reservations.addInstallmentRow}</span>
            </button>
            {firstDueDate && (
              <button
                type="button"
                onClick={handleApplyMonthlyDates}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                <Calendar className="h-3.5 w-3.5" />
                <span>{t.reservations.applyMonthlyDatesAction}</span>
              </button>
            )}
          </div>
          {calc.manualCount > 0 && (
            <button
              type="button"
              onClick={handleReturnAllToAuto}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              <span>{t.reservations.returnAllToAutoAction}</span>
            </button>
          )}
        </div>
      )}

      {/* Installments Editable / Preview List */}
      <div className="max-h-80 overflow-auto rounded-xl border border-slate-200 bg-white">
        <table className="w-full min-w-[600px] text-left text-xs">
          <thead className="sticky top-0 z-10 border-b border-slate-200 bg-slate-50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            <tr>
              <th className="px-3 py-2.5">#</th>
              <th className="px-3 py-2.5">{t.common.amount} (R$)</th>
              <th className="px-3 py-2.5">{t.installments.dueDate}</th>
              <th className="px-3 py-2.5">
                {t.reservations.installmentDescriptionColumn}
              </th>
              <th className="px-3 py-2.5">{t.reservations.configurationModeColumn}</th>
              {mode === "CUSTOM" && <th className="px-3 py-2.5 text-right">{t.common.actions}</th>}
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {calc.installments.map((row, idx) => {
              const draft = drafts[idx];
              const isManual = row.manualAmount;
              const hasPaid = row.paidAmount > 0;
              return (
                <tr
                  key={row.key}
                  className={
                    row.invalidReason
                      ? "bg-rose-50/50"
                      : isManual
                        ? "bg-amber-50/30"
                        : "hover:bg-slate-50/70"
                  }
                >
                  <td className="tabular-nums px-3 py-2 font-bold text-slate-800">
                    {showReconfigMode
                      ? `${preservedCount + row.installmentNumber}/${preservedCount + calc.installments.length}`
                      : `${row.installmentNumber}/${calc.installments.length}`}
                    {showReconfigMode && (
                      <span className="ml-1.5 inline-block rounded bg-indigo-50 px-1.5 py-0.5 text-[10px] font-semibold text-indigo-700">
                        {t.reservations.reconfigNewInstallmentBadge}
                      </span>
                    )}
                    {!showReconfigMode && hasPaid && (
                      <span className="ml-1.5 inline-block rounded bg-emerald-50 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-700">
                        {formatCurrency(row.paidAmount)}
                      </span>
                    )}
                  </td>
                  <td className="px-3 py-2">
                    {mode === "CUSTOM" ? (
                      <CurrencyInput
                        valueCents={
                          isManual
                            ? parseBrlToCents(draft?.amountInput ?? "", {
                                allowCanonicalDotDecimal: true,
                              })
                            : row.amount > 0
                              ? decimalToCents(row.amount)
                              : null
                        }
                        onChangeCents={(nextCents) => handleAmountChange(idx, nextCents)}
                        className={`tabular-nums w-32 rounded-lg border px-2.5 py-1.5 text-xs font-semibold outline-none ${
                          row.invalidReason
                            ? "border-rose-400 bg-white text-rose-900 focus:border-rose-600"
                            : isManual
                              ? "border-amber-400 bg-white text-slate-900 focus:border-indigo-500"
                              : "border-slate-200 bg-slate-50 text-slate-700 focus:border-indigo-500 focus:bg-white"
                        }`}
                      />
                    ) : (
                      <span className="tabular-nums font-semibold text-slate-900">
                        {formatCurrency(row.amount)}
                      </span>
                    )}
                  </td>
                  <td className="px-3 py-2">
                    {mode === "CUSTOM" ? (
                      <input
                        type="date"
                        value={draft?.dueDate ?? row.dueDate ?? ""}
                        onChange={(e) => handleDueDateChange(idx, e.target.value)}
                        className="rounded-lg border border-slate-200 bg-white px-2 py-1.5 text-xs text-slate-800 outline-none focus:border-indigo-500"
                      />
                    ) : (
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="text-slate-700">
                          {row.dueDate ? formatDate(row.dueDate, locale) : "—"}
                        </span>
                        {idx > 0 &&
                          row.dueDate &&
                          wasDueDateAdjustedForShortMonth(row.dueDate, numericDay) && (
                            <span className="rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-medium text-amber-800 ring-1 ring-inset ring-amber-200">
                              {t.reservations.adjustedToLastDayOfMonth}
                            </span>
                          )}
                      </div>
                    )}
                  </td>
                  <td className="px-3 py-2">
                    {mode === "CUSTOM" ? (
                      <input
                        type="text"
                        maxLength={180}
                        value={draft?.description ?? ""}
                        onChange={(e) => handleDescriptionChange(idx, e.target.value)}
                        placeholder={t.reservations.installmentDescriptionPlaceholder}
                        className="w-full min-w-[140px] rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-800 outline-none focus:border-indigo-500"
                      />
                    ) : (
                      <span className="text-slate-400">—</span>
                    )}
                  </td>
                  <td className="px-3 py-2">
                    {isManual ? (
                      <span className="inline-flex items-center gap-1 rounded-md bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                        <Lock className="h-3 w-3" />
                        <span>{t.reservations.manualIndicator}</span>
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 rounded-md bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">
                        <Sparkles className="h-3 w-3" />
                        <span>{t.reservations.autoIndicator}</span>
                      </span>
                    )}
                  </td>
                  {mode === "CUSTOM" && (
                    <td className="px-3 py-2 text-right">
                      <div className="inline-flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => handleToggleManual(idx)}
                          title={
                            isManual
                              ? t.reservations.returnToAutoAction
                              : t.reservations.setManualAction
                          }
                          className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-[11px] font-semibold text-slate-700 hover:bg-slate-50"
                        >
                          {isManual
                            ? t.reservations.returnToAutoAction
                            : t.reservations.setManualAction}
                        </button>
                        {calc.installments.length > 1 && (
                          <button
                            type="button"
                            disabled={hasPaid}
                            onClick={() => handleRemoveRow(idx)}
                            title={
                              hasPaid
                                ? t.reservations.cannotRemovePaidInstallment
                                : t.reservations.removeInstallmentAction
                            }
                            className="rounded-lg p-1 text-rose-500 hover:bg-rose-50 disabled:cursor-not-allowed disabled:opacity-30"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Real-Time Financial Summary */}
      <div className="rounded-xl border border-slate-200 bg-white p-3.5">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <span className="text-xs font-bold uppercase tracking-wider text-slate-600">
            {showReconfigMode ? t.reservations.reconfigPreviewTitle : t.nav.financialSummary}
          </span>
          {statusBadge}
        </div>

        {showReconfigMode ? (
          <div className="space-y-2.5">
            <div className="grid grid-cols-2 gap-2.5 text-xs sm:grid-cols-3">
              <div className="rounded-lg bg-slate-50 p-2.5">
                <p className="text-[11px] text-slate-500">{t.reservations.summarySaleTotal}</p>
                <p className="tabular-nums mt-0.5 font-bold text-slate-900">
                  {formatCurrency(saleTotalDisplay)}
                </p>
              </div>
              <div className="rounded-lg bg-emerald-50/70 p-2.5">
                <p className="text-[11px] text-emerald-800">
                  {t.reservations.reconfigPreservedPaidTotal}
                </p>
                <p className="tabular-nums mt-0.5 font-bold text-emerald-900">
                  {formatCurrency(paidRecorded)}
                </p>
              </div>
              <div className="rounded-lg bg-indigo-50/60 p-2.5">
                <p className="text-[11px] text-indigo-800">
                  {t.reservations.reconfigOutstandingAvailableLabel}
                </p>
                <p className="tabular-nums mt-0.5 font-bold text-indigo-900">
                  {formatCurrency(calc.totalSaleAmount)}
                </p>
              </div>
              <div className="rounded-lg bg-slate-50 p-2.5">
                <p className="text-[11px] text-slate-500">
                  {t.reservations.reconfigNewInstallmentsTotal}
                </p>
                <p className="tabular-nums mt-0.5 font-bold text-slate-900">
                  {formatCurrency(calc.totalScheduledAmount)}
                </p>
              </div>
              <div className="rounded-lg bg-slate-50 p-2.5">
                <p className="text-[11px] text-slate-500">
                  {t.reservations.reconfigCombinedTotal}
                </p>
                <p className="tabular-nums mt-0.5 font-bold text-slate-900">
                  {formatCurrency(paidRecorded + calc.totalScheduledAmount)}
                </p>
              </div>
              <div className="rounded-lg bg-slate-50 p-2.5">
                <p className="text-[11px] text-slate-500">{t.reservations.summaryDifference}</p>
                <p
                  className={`tabular-nums mt-0.5 font-bold ${
                    calc.differenceFromTotal === 0
                      ? "text-emerald-700"
                      : calc.differenceFromTotal > 0
                        ? "text-rose-700"
                        : "text-amber-700"
                  }`}
                >
                  {calc.differenceFromTotal > 0 ? "+" : ""}
                  {formatCurrency(calc.differenceFromTotal)}
                </p>
              </div>
            </div>
            {mode === "CUSTOM" && (
              <div className="flex flex-wrap items-center gap-4 border-t border-slate-100 pt-2 text-[11px] text-slate-600">
                <span>
                  {t.reservations.summaryManualTotal}:{" "}
                  <strong className="tabular-nums text-amber-800">
                    {formatCurrency(calc.totalManualAmount)} ({calc.manualCount})
                  </strong>
                </span>
                <span>
                  {t.reservations.summaryAutoTotal}:{" "}
                  <strong className="tabular-nums text-indigo-800">
                    {formatCurrency(calc.totalAutomaticAmount)} ({calc.automaticCount})
                  </strong>
                </span>
              </div>
            )}
          </div>
        ) : (
          <div className="grid grid-cols-2 gap-2.5 text-xs sm:grid-cols-3">
            <div className="rounded-lg bg-slate-50 p-2.5">
              <p className="text-[11px] text-slate-500">{t.reservations.summarySaleTotal}</p>
              <p className="tabular-nums mt-0.5 font-bold text-slate-900">
                {formatCurrency(calc.totalSaleAmount)}
              </p>
            </div>
            <div className="rounded-lg bg-amber-50/60 p-2.5">
              <p className="text-[11px] text-amber-800">{t.reservations.summaryManualTotal}</p>
              <p className="tabular-nums mt-0.5 font-bold text-amber-900">
                {formatCurrency(calc.totalManualAmount)} ({calc.manualCount})
              </p>
            </div>
            <div className="rounded-lg bg-indigo-50/60 p-2.5">
              <p className="text-[11px] text-indigo-800">{t.reservations.summaryAutoTotal}</p>
              <p className="tabular-nums mt-0.5 font-bold text-indigo-900">
                {formatCurrency(calc.totalAutomaticAmount)} ({calc.automaticCount})
              </p>
            </div>
            <div className="rounded-lg bg-slate-50 p-2.5">
              <p className="text-[11px] text-slate-500">
                {t.reservations.summaryScheduledTotal}
              </p>
              <p className="tabular-nums mt-0.5 font-bold text-slate-900">
                {formatCurrency(calc.totalScheduledAmount)}
              </p>
            </div>
            <div className="rounded-lg bg-slate-50 p-2.5">
              <p className="text-[11px] text-slate-500">
                {t.reservations.summaryRemainingBalance}
              </p>
              <p
                className={`tabular-nums mt-0.5 font-bold ${
                  calc.remainingUnscheduledBalance > 0
                    ? "text-amber-700"
                    : calc.remainingUnscheduledBalance < 0
                      ? "text-rose-700"
                      : "text-emerald-700"
                }`}
              >
                {formatCurrency(Math.max(0, calc.remainingUnscheduledBalance))}
              </p>
            </div>
            <div className="rounded-lg bg-slate-50 p-2.5">
              <p className="text-[11px] text-slate-500">{t.reservations.summaryDifference}</p>
              <p
                className={`tabular-nums mt-0.5 font-bold ${
                  calc.differenceFromTotal === 0
                    ? "text-emerald-700"
                    : calc.differenceFromTotal > 0
                      ? "text-rose-700"
                      : "text-amber-700"
                }`}
              >
                {calc.differenceFromTotal > 0 ? "+" : ""}
                {formatCurrency(calc.differenceFromTotal)}
              </p>
            </div>
          </div>
        )}

        {/* Validation Messages */}
        {calc.status === "EXCEEDING" && (
          <p className="mt-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
            {t.reservations.scheduleErrorExceeding}
          </p>
        )}
        {calc.status !== "EXCEEDING" && calc.allManualMismatch && (
          <p className="mt-2.5 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-medium text-amber-800">
            {t.reservations.scheduleErrorAllManualMismatch}
          </p>
        )}
        {calc.hasBelowPaidInstallment && (
          <p className="mt-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
            {t.reservations.scheduleErrorBelowPaid}
          </p>
        )}
        {!calc.allManualMismatch &&
          calc.status === "BALANCED" &&
          (calc.hasNegativeInstallment || calc.hasZeroInstallment) &&
          calc.totalSaleAmount > 0 && (
            <p className="mt-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
              {t.reservations.scheduleErrorNegativeOrZero}
            </p>
          )}
      </div>
    </div>
  );
}
