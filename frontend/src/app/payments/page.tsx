"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { CreditCard, RotateCcw, XCircle } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { paymentsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency, formatDateTime } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { PaymentMethod, PaymentResponse, PaymentStatus } from "@/types/api";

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

function PaymentsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as PaymentStatus | null) || "";
  const methodParam = (searchParams.get("paymentMethod") as PaymentMethod | null) || "";

  const [payments, setPayments] = useState<PaymentResponse[]>([]);
  const [loading, setLoading] = useState(true);

  const [actionTarget, setActionTarget] = useState<{
    payment: PaymentResponse;
    type: "cancel" | "refund";
  } | null>(null);
  const [actionNotes, setActionNotes] = useState("");
  const [acting, setActing] = useState(false);

  const loadPayments = useCallback(async () => {
    setLoading(true);
    try {
      const res = await paymentsApi.list({
        status: statusParam || undefined,
        paymentMethod: methodParam || undefined,
      });
      setPayments(res);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [methodParam, statusParam, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadPayments();
  }, [loadPayments]);

  const updateFilter = (nextStatus: string, nextMethod: string) => {
    const qs = new URLSearchParams();
    if (nextStatus) qs.set("status", nextStatus);
    if (nextMethod) qs.set("paymentMethod", nextMethod);
    const str = qs.toString();
    router.replace(str ? `/payments?${str}` : "/payments");
  };

  const handleAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actionTarget) return;
    setActing(true);
    try {
      if (actionTarget.type === "cancel") {
        await paymentsApi.cancel(actionTarget.payment.id, {
          notes: actionNotes.trim() || null,
        });
        toast.success(t.payments.paymentCancelledToast);
      } else {
        await paymentsApi.refund(actionTarget.payment.id, {
          notes: actionNotes.trim() || null,
        });
        toast.success(t.payments.paymentRefundedToast);
      }
      setActionTarget(null);
      setActionNotes("");
      await loadPayments();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActing(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader title={t.payments.title} subtitle={t.payments.subtitle} />

      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
          {STATUS_OPTIONS.map((st) => (
            <button
              key={st || "ALL"}
              type="button"
              onClick={() => updateFilter(st, methodParam)}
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

        <select
          value={methodParam}
          onChange={(e) => updateFilter(statusParam, e.target.value)}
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
                    <th className="px-5 py-3.5">{t.payments.paymentDate}</th>
                    <th className="px-4 py-3.5">{t.payments.paymentMethod}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5">{t.payments.transactionReference}</th>
                    <th className="px-4 py-3.5">{t.common.notes}</th>
                    <th className="px-4 py-3.5 text-right">{t.common.amount}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {payments.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5 text-slate-700">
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
                        {p.status === "CONFIRMED" && (
                          <div className="flex items-center justify-end gap-1.5">
                            <button
                              type="button"
                              onClick={() => {
                                setActionNotes("");
                                setActionTarget({ payment: p, type: "cancel" });
                              }}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-rose-50 hover:text-rose-700"
                            >
                              <XCircle className="h-3.5 w-3.5" />
                              <span>{t.common.cancel}</span>
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setActionNotes("");
                                setActionTarget({ payment: p, type: "refund" });
                              }}
                              className="inline-flex items-center gap-1 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs font-medium text-amber-800 hover:bg-amber-100"
                            >
                              <RotateCcw className="h-3.5 w-3.5" />
                              <span>{t.enums.paymentStatus.REFUNDED}</span>
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {payments.map((p) => (
              <div
                key={p.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="tabular-nums text-base font-bold text-slate-900">
                      {formatCurrency(p.amount)}
                    </p>
                    <p className="text-xs text-slate-500">
                      {formatDateTime(p.paymentDate, locale)}
                    </p>
                  </div>
                  <div className="flex flex-col items-end gap-1">
                    <EnumBadge category="paymentMethod" value={p.paymentMethod} />
                    <EnumBadge category="paymentStatus" value={p.status} />
                  </div>
                </div>
                {p.notes && <p className="mt-2 text-xs text-slate-500">{p.notes}</p>}
                {p.status === "CONFIRMED" && (
                  <div className="mt-3 flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        setActionNotes("");
                        setActionTarget({ payment: p, type: "cancel" });
                      }}
                      className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700"
                    >
                      {t.payments.cancelPayment}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setActionNotes("");
                        setActionTarget({ payment: p, type: "refund" });
                      }}
                      className="rounded-lg bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-800"
                    >
                      {t.payments.refundPayment}
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        </>
      )}

      <Modal
        open={Boolean(actionTarget)}
        onClose={() => setActionTarget(null)}
        title={
          actionTarget?.type === "refund"
            ? t.payments.refundPaymentTitle
            : t.payments.cancelPaymentTitle
        }
        subtitle={
          actionTarget
            ? `${formatCurrency(actionTarget.payment.amount)} · ${t.enums.paymentMethod[actionTarget.payment.paymentMethod]}`
            : undefined
        }
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setActionTarget(null)}
              disabled={acting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="payment-action-form"
              disabled={acting}
              className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
            >
              {acting ? t.common.saving : t.common.confirm}
            </button>
          </>
        }
      >
        <form id="payment-action-form" onSubmit={handleAction} className="space-y-4">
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
