"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { CreditCard, Edit3, RotateCcw, Trash2 } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Modal } from "@/components/ui/Modal";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { CurrencyInput } from "@/components/ui/CurrencyInput";
import { centsToApiNumber, decimalToCents } from "@/lib/currency";
import { reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  formatCurrency,
  formatDateTime,
  formatReservationInstallmentLabel,
  formatReservationPaymentLabel,
  formatSaleInstallmentLabel,
  formatSalePaymentLabel,
  isSalleRecord,
  toIsoInstantFromLocalInput,
  toLocalDateTimeInputValue,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  PaymentMethod,
  PaymentStatus,
  ReservationPaymentResponse,
} from "@/types/api";

const STATUS_OPTIONS: Array<PaymentStatus | ""> = ["", "CONFIRMED", "CANCELLED", "REFUNDED"];
const METHOD_OPTIONS: Array<PaymentMethod | ""> = [
  "",
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];
const EDITABLE_METHODS: PaymentMethod[] = [
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];

type PaymentSource = "ALL" | "SALE" | "RESERVATION";

type UnifiedPaymentRow = {
  source: "SALE" | "RESERVATION";
  id: string;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate: string;
  status: PaymentStatus;
  transactionReference: string | null;
  notes: string | null;
  createdAt: string;
  raw: ReservationPaymentResponse;
};

function PaymentsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as PaymentStatus | null) || "";
  const methodParam = (searchParams.get("paymentMethod") as PaymentMethod | null) || "";
  const sourceParam = ((searchParams.get("source") as PaymentSource | null) || "ALL") as PaymentSource;

  const [payments, setPayments] = useState<UnifiedPaymentRow[]>([]);
  const requestKey = `${statusParam}:${methodParam}:${sourceParam}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;

  const [refundTarget, setRefundTarget] = useState<UnifiedPaymentRow | null>(null);
  const [actionNotes, setActionNotes] = useState("");
  const [acting, setActing] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState<UnifiedPaymentRow | null>(null);
  const [deleting, setDeleting] = useState(false);

  const [correctTarget, setCorrectTarget] = useState<UnifiedPaymentRow | null>(null);
  const [corrMaxPayable, setCorrMaxPayable] = useState<number | null>(null);
  const [corrAmountCents, setCorrAmountCents] = useState<number | null>(null);
  const [corrMethod, setCorrMethod] = useState<PaymentMethod>("PIX");
  const [corrDate, setCorrDate] = useState("");
  const [corrRef, setCorrRef] = useState("");
  const [corrNotes, setCorrNotes] = useState("");
  const [savingCorrection, setSavingCorrection] = useState(false);

  const fetchPayments = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const resList = await reservationsApi.listPayments({
          status: statusParam || undefined,
          paymentMethod: methodParam || undefined,
        });
        if (!isActive()) return;
        const combined: UnifiedPaymentRow[] = resList
          .map((p) => {
            const isSalle = isSalleRecord({
              status: p.reservationStatus,
              origin: p.reservationOrigin,
            });
            return {
              source: (isSalle ? "SALE" : "RESERVATION") as "SALE" | "RESERVATION",
              id: p.id,
              amount: p.amount,
              paymentMethod: p.paymentMethod,
              paymentDate: p.paymentDate,
              status: p.status,
              transactionReference: p.transactionReference,
              notes: p.notes,
              createdAt: p.createdAt,
              raw: p,
            };
          })
          .filter((row) => sourceParam === "ALL" || row.source === sourceParam)
          .sort(
            (a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime()
          );
        setPayments(combined);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [methodParam, requestKey, sourceParam, statusParam, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const resList = await reservationsApi.listPayments({
          status: statusParam || undefined,
          paymentMethod: methodParam || undefined,
        });
        if (!active) return;
        const combined: UnifiedPaymentRow[] = resList
          .map((p) => {
            const isSalle = isSalleRecord({
              status: p.reservationStatus,
              origin: p.reservationOrigin,
            });
            return {
              source: (isSalle ? "SALE" : "RESERVATION") as "SALE" | "RESERVATION",
              id: p.id,
              amount: p.amount,
              paymentMethod: p.paymentMethod,
              paymentDate: p.paymentDate,
              status: p.status,
              transactionReference: p.transactionReference,
              notes: p.notes,
              createdAt: p.createdAt,
              raw: p,
            };
          })
          .filter((row) => sourceParam === "ALL" || row.source === sourceParam)
          .sort(
            (a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime()
          );
        setPayments(combined);
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoadedKey(requestKey);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [methodParam, requestKey, sourceParam, statusParam, toast, t.common.unexpectedError]);

  const loadPayments = useCallback(async () => {
    setReloading(true);
    try {
      await fetchPayments();
    } finally {
      setReloading(false);
    }
  }, [fetchPayments]);

  const updateFilter = (nextStatus: string, nextMethod: string, nextSource: PaymentSource = sourceParam) => {
    const qs = new URLSearchParams();
    if (nextStatus) qs.set("status", nextStatus);
    if (nextMethod) qs.set("paymentMethod", nextMethod);
    if (nextSource && nextSource !== "ALL") qs.set("source", nextSource);
    const str = qs.toString();
    router.replace(str ? `/payments?${str}` : "/payments");
  };

  const openCorrectionModal = async (p: UnifiedPaymentRow) => {
    setCorrectTarget(p);
    setCorrMaxPayable(null);
    setCorrAmountCents(decimalToCents(p.amount));
    setCorrMethod(p.paymentMethod);
    setCorrDate(toLocalDateTimeInputValue(p.paymentDate));
    setCorrRef(p.transactionReference || "");
    setCorrNotes(p.notes || "");
    try {
      const res = await reservationsApi.getById(p.raw.reservationId);
      const inst = p.raw.reservationInstallmentId
        ? (res.installments || []).find((i) => i.id === p.raw.reservationInstallmentId)
        : undefined;
      setCorrMaxPayable(
        (inst ? Number(inst.outstandingBalance) : Number(res.outstandingBalance)) +
          Number(p.amount)
      );
    } catch {
      setCorrMaxPayable(null);
    }
  };

  const handleRefundAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!refundTarget) return;
    setActing(true);
    try {
      const payload = { notes: actionNotes.trim() || null };
      await reservationsApi.refundPayment(refundTarget.raw.reservationId, refundTarget.id, payload);
      toast.success(t.payments.paymentRefundedToast);
      setRefundTarget(null);
      setActionNotes("");
      await loadPayments();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActing(false);
    }
  };

  const handleDeleteConfirm = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await reservationsApi.deletePayment(deleteTarget.raw.reservationId, deleteTarget.id);
      toast.success(t.payments.paymentDeletedToast);
      setDeleteTarget(null);
      await loadPayments();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeleting(false);
    }
  };

  const handleDeleteAndReregister = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!correctTarget) return;
    if (corrAmountCents === null || corrAmountCents <= 0) {
      toast.error(t.common.unexpectedError);
      return;
    }
    const maxCents = corrMaxPayable != null ? decimalToCents(corrMaxPayable) : null;
    if (maxCents != null && corrAmountCents > maxCents) {
      toast.error(t.reconciliation.scenarioExceedsTotalTitle);
      return;
    }
    const parsedAmount = centsToApiNumber(corrAmountCents);
    setSavingCorrection(true);
    try {
      await reservationsApi.deletePayment(
        correctTarget.raw.reservationId,
        correctTarget.id
      );
      await reservationsApi.recordPayment(correctTarget.raw.reservationId, {
        reservationInstallmentId: correctTarget.raw.reservationInstallmentId || null,
        amount: parsedAmount,
        paymentMethod: corrMethod,
        paymentDate: toIsoInstantFromLocalInput(corrDate),
        transactionReference: corrRef.trim() || null,
        notes: corrNotes.trim() || null,
      });
      toast.success(t.payments.paymentCorrectedToast);
      setCorrectTarget(null);
      await loadPayments();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      await loadPayments();
    } finally {
      setSavingCorrection(false);
    }
  };

  const formatPaymentRowLabel = (row: UnifiedPaymentRow) => {
    if (row.source === "SALE") {
      return formatSalePaymentLabel(
        {
          saleNumber: row.raw.reservationNumber,
          saleId: row.raw.reservationId,
          paymentNumber: row.raw.paymentNumber,
          expectedPayments: row.raw.expectedPayments,
        },
        locale
      );
    }
    return formatReservationPaymentLabel(
      {
        reservationNumber: row.raw.reservationNumber,
        reservationId: row.raw.reservationId,
        paymentNumber: row.raw.paymentNumber,
        expectedPayments: row.raw.expectedPayments,
      },
      locale
    );
  };

  const formatInstallmentRowLabel = (row: UnifiedPaymentRow) => {
    if (row.raw.installmentNumber == null) {
      return row.raw.downPayment
        ? t.reservations.downPaymentBadge
        : t.reservations.unassignedPayment;
    }
    if (row.source === "SALE") {
      return formatSaleInstallmentLabel(
        {
          saleNumber: row.raw.reservationNumber,
          saleId: row.raw.reservationId,
          installmentNumber: row.raw.installmentNumber,
          totalInstallments: row.raw.totalInstallments,
        },
        locale
      );
    }
    return formatReservationInstallmentLabel(
      {
        reservationNumber: row.raw.reservationNumber,
        reservationId: row.raw.reservationId,
        installmentNumber: row.raw.installmentNumber,
        totalInstallments: row.raw.totalInstallments,
      },
      locale
    );
  };

  const detailHrefForRow = (row: UnifiedPaymentRow): string | null => {
    return `/reservations/detail?id=${row.raw.reservationId}`;
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader title={t.payments.title} subtitle={t.payments.subtitle} />

      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
            {(
              [
                { id: "ALL", label: t.payments.sourceAll },
                { id: "SALE", label: t.payments.sourceSales },
                { id: "RESERVATION", label: t.payments.sourceReservations },
              ] as Array<{ id: PaymentSource; label: string }>
            ).map((src) => (
              <button
                key={src.id}
                type="button"
                onClick={() => updateFilter(statusParam, methodParam, src.id)}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition sm:text-sm ${
                  sourceParam === src.id
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                {src.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
            {STATUS_OPTIONS.map((st) => (
              <button
                key={st || "ALL"}
                type="button"
                onClick={() => updateFilter(st, methodParam, sourceParam)}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition sm:text-sm ${
                  statusParam === st
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                {st ? t.enums.paymentStatus[st] : t.common.all}
              </button>
            ))}
          </div>
        </div>

        <select
          value={methodParam}
          onChange={(e) => updateFilter(statusParam, e.target.value, sourceParam)}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          {METHOD_OPTIONS.map((m) => (
            <option key={m || "ALL"} value={m}>
              {m ? t.enums.paymentMethod[m] : `${t.payments.paymentMethod}: ${t.common.all}`}
            </option>
          ))}
        </select>
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : payments.length === 0 ? (
        <EmptyState title={t.common.noData} icon={<CreditCard className="h-6 w-6" />} />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.payments.paymentSequence}</th>
                    <th className="px-4 py-3.5">{t.payments.installmentColumn}</th>
                    <th className="px-4 py-3.5">{t.payments.paymentDate}</th>
                    <th className="px-4 py-3.5">{t.payments.paymentMethod}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5">{t.payments.transactionReference}</th>
                    <th className="px-4 py-3.5">{t.common.notes}</th>
                    <th className="px-4 py-3.5 text-right">{t.common.amount}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {payments.map((p) => {
                    const href = detailHrefForRow(p);
                    const payLabel = formatPaymentRowLabel(p);
                    const instLabel = formatInstallmentRowLabel(p);
                    return (
                      <tr key={`${p.source}-${p.id}`} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5 font-semibold text-indigo-700">
                          {href ? (
                            <Link href={href} className="hover:underline">
                              {payLabel}
                            </Link>
                          ) : (
                            payLabel
                          )}
                        </td>
                        <td className="px-4 py-3.5 font-medium text-slate-800">
                          {instLabel}
                        </td>
                        <td className="px-4 py-3.5 text-slate-700">
                          {formatDateTime(p.paymentDate, locale)}
                        </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="paymentMethod" value={p.paymentMethod} />
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="paymentStatus" value={p.status} />
                      </td>
                      <td className="px-4 py-3.5 text-slate-500">
                        {p.transactionReference || "—"}
                      </td>
                      <td className="max-w-xs truncate px-4 py-3.5 text-slate-500">
                        {p.notes || "—"}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-bold text-slate-900">
                        {formatCurrency(p.amount)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          {p.status === "CONFIRMED" && (
                            <>
                              <button
                                type="button"
                                onClick={() => void openCorrectionModal(p)}
                                className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-xs font-medium text-indigo-700 hover:bg-indigo-100"
                              >
                                <Edit3 className="h-3.5 w-3.5" />
                                <span>{t.payments.correctPayment}</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setActionNotes("");
                                  setRefundTarget(p);
                                }}
                                className="inline-flex items-center gap-1 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs font-medium text-amber-800 hover:bg-amber-100"
                              >
                                <RotateCcw className="h-3.5 w-3.5" />
                                <span>{t.enums.paymentStatus.REFUNDED}</span>
                              </button>
                            </>
                          )}
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(p)}
                            title={t.payments.deletePayment}
                            className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-100"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            <span>{t.common.delete}</span>
                          </button>
                        </div>
                      </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {payments.map((p) => (
              <div
                key={`${p.source}-${p.id}`}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="tabular-nums text-base font-bold text-slate-900">
                      {formatCurrency(p.amount)}
                    </p>
                    <p className="text-xs font-semibold text-indigo-700">
                      {formatPaymentRowLabel(p)}
                    </p>
                    <p className="text-xs text-slate-600">
                      {formatInstallmentRowLabel(p)} · {formatDateTime(p.paymentDate, locale)}
                    </p>
                  </div>
                  <div className="flex flex-col items-end gap-1">
                    <EnumBadge category="paymentMethod" value={p.paymentMethod} />
                    <EnumBadge category="paymentStatus" value={p.status} />
                  </div>
                </div>
                {p.notes && <p className="mt-2 text-xs text-slate-500">{p.notes}</p>}
                <div className="mt-3 flex flex-wrap justify-end gap-2">
                  {p.status === "CONFIRMED" && (
                    <>
                      <button
                        type="button"
                        onClick={() => void openCorrectionModal(p)}
                        className="rounded-lg bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700"
                      >
                        {t.payments.correctPayment}
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setActionNotes("");
                          setRefundTarget(p);
                        }}
                        className="rounded-lg bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-800"
                      >
                        {t.payments.refundPayment}
                      </button>
                    </>
                  )}
                  <button
                    type="button"
                    onClick={() => setDeleteTarget(p)}
                    className="rounded-lg bg-rose-50 px-3 py-1.5 text-xs font-semibold text-rose-700"
                  >
                    {t.common.delete}
                  </button>
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      {/* Payment Correction / Deletion Modal */}
      <Modal
        open={Boolean(correctTarget)}
        onClose={() => !savingCorrection && setCorrectTarget(null)}
        title={t.payments.correctPaymentTitle}
        subtitle={
          correctTarget
            ? `${formatPaymentRowLabel(correctTarget)} · ${t.payments.correctPaymentSubtitle}`
            : t.payments.correctPaymentSubtitle
        }
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setCorrectTarget(null)}
              disabled={savingCorrection}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="correct-payment-form"
              disabled={savingCorrection}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {savingCorrection ? t.common.saving : t.payments.deleteAndReregister}
            </button>
          </>
        }
      >
        <form id="correct-payment-form" onSubmit={handleDeleteAndReregister} className="space-y-4">
          {corrMaxPayable != null && (
            <p className="rounded-xl bg-slate-50 px-3.5 py-2 text-xs font-medium text-slate-600">
              {t.payments.maxPayable}:{" "}
              <strong className="text-slate-900">{formatCurrency(corrMaxPayable)}</strong>
            </p>
          )}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.common.amount} required>
              <CurrencyInput
                valueCents={corrAmountCents}
                onChangeCents={setCorrAmountCents}
                required
                aria-invalid={
                  corrMaxPayable != null &&
                  corrAmountCents != null &&
                  corrAmountCents > decimalToCents(corrMaxPayable)
                }
              />
            </FormField>
            <FormField label={t.payments.paymentMethod} required>
              <select
                value={corrMethod}
                onChange={(e) => setCorrMethod(e.target.value as PaymentMethod)}
                className={inputClassName}
              >
                {EDITABLE_METHODS.map((m) => (
                  <option key={m} value={m}>
                    {t.enums.paymentMethod[m]}
                  </option>
                ))}
              </select>
            </FormField>
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.payments.paymentDate}>
              <input
                type="datetime-local"
                value={corrDate}
                onChange={(e) => setCorrDate(e.target.value)}
                className={inputClassName}
              />
            </FormField>
            <FormField label={t.payments.transactionReference}>
              <input
                type="text"
                maxLength={150}
                value={corrRef}
                onChange={(e) => setCorrRef(e.target.value)}
                className={inputClassName}
              />
            </FormField>
          </div>
          <FormField label={t.common.notes}>
            <textarea
              rows={2}
              maxLength={2000}
              value={corrNotes}
              onChange={(e) => setCorrNotes(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>

      {/* Commercial Refund Modal */}
      <Modal
        open={Boolean(refundTarget)}
        onClose={() => setRefundTarget(null)}
        title={t.payments.refundPaymentTitle}
        subtitle={
          refundTarget
            ? `${formatCurrency(refundTarget.amount)} · ${t.enums.paymentMethod[refundTarget.paymentMethod]}`
            : undefined
        }
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setRefundTarget(null)}
              disabled={acting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="payment-refund-form"
              disabled={acting}
              className="rounded-xl bg-amber-600 px-4 py-2 text-sm font-semibold text-white hover:bg-amber-700 disabled:opacity-50"
            >
              {acting ? t.common.saving : t.common.confirm}
            </button>
          </>
        }
      >
        <form id="payment-refund-form" onSubmit={handleRefundAction} className="space-y-4">
          <FormField label={t.payments.actionNotesLabel}>
            <textarea
              rows={3}
              maxLength={2000}
              value={actionNotes}
              onChange={(e) => setActionNotes(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onClose={() => !deleting && setDeleteTarget(null)}
        onConfirm={handleDeleteConfirm}
        title={t.payments.deletePaymentTitle}
        message={t.payments.deletePaymentMessage}
        confirmLabel={t.payments.deletePayment}
        variant="danger"
        loading={deleting}
      />
    </AppShell>
  );
}

export default function PaymentsPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <PaymentsContent />
    </Suspense>
  );
}
