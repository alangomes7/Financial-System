"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  BellRing,
  CheckCircle2,
  CreditCard,
  DollarSign,
  Download,
  Edit3,
  PackageCheck,
  Percent,
  RotateCcw,
  Wallet,
  XCircle,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Modal } from "@/components/ui/Modal";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { customersApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName, saveDownloadedFile } from "@/lib/file-saver";
import {
  formatAddressLine,
  formatCpf,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatPhone,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  PaymentMethod,
  ReservationPaymentResponse,
  ReservationResponse,
} from "@/types/api";

const PAYMENT_METHODS: PaymentMethod[] = [
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];

function todayDateInput(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function ReservationDetailContent() {
  const searchParams = useSearchParams();
  const reservationId = searchParams.get("id") || "";
  const { locale, t } = useLocale();
  const toast = useToast();

  const [reservation, setReservation] = useState<ReservationResponse | null>(null);
  const [customer, setCustomer] = useState<CustomerResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [downloadingPdf, setDownloadingPdf] = useState(false);

  // Payment modal state
  const [payOpen, setPayOpen] = useState(false);
  const [payAmount, setPayAmount] = useState("");
  const [payMethod, setPayMethod] = useState<PaymentMethod>("PIX");
  const [payDate, setPayDate] = useState(todayDateInput);
  const [payReference, setPayReference] = useState("");
  const [payNotes, setPayNotes] = useState("");
  const [paySubmitting, setPaySubmitting] = useState(false);

  // Edit modal state
  const [editOpen, setEditOpen] = useState(false);
  const [editExpectedDate, setEditExpectedDate] = useState("");
  const [editTotalAmount, setEditTotalAmount] = useState("");
  const [editNotes, setEditNotes] = useState("");
  const [editSubmitting, setEditSubmitting] = useState(false);

  // Deliver / cancel dialogs
  const [deliverOpen, setDeliverOpen] = useState(false);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [lifecycleLoading, setLifecycleLoading] = useState(false);

  // Cancel / refund payment dialog
  const [paymentActionTarget, setPaymentActionTarget] = useState<{
    payment: ReservationPaymentResponse;
    mode: "cancel" | "refund";
  } | null>(null);
  const [paymentActionReason, setPaymentActionReason] = useState("");
  const [paymentActionLoading, setPaymentActionLoading] = useState(false);

  const loadReservation = useCallback(async () => {
    if (!reservationId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    try {
      const res = await reservationsApi.getById(reservationId);
      setReservation(res);
      try {
        const cust = await customersApi.get(res.customerId);
        setCustomer(cust);
      } catch {
        setCustomer(null);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [reservationId, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadReservation();
  }, [loadReservation]);

  const openPaymentModal = () => {
    if (!reservation) return;
    setPayAmount("");
    setPayMethod("PIX");
    setPayDate(todayDateInput());
    setPayReference("");
    setPayNotes("");
    setPayOpen(true);
  };

  const openEditModal = () => {
    if (!reservation) return;
    setEditExpectedDate(reservation.expectedDeliveryDate || "");
    setEditTotalAmount(Number(reservation.totalAmount).toFixed(2));
    setEditNotes(reservation.notes || "");
    setEditOpen(true);
  };

  const handleRecordPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;

    const amountNum = Number(payAmount);
    if (!Number.isFinite(amountNum) || amountNum <= 0) {
      toast.error(t.reservations.validationPaymentPositive);
      return;
    }
    const maxAllowed = Number(reservation.outstandingBalance);
    if (amountNum - maxAllowed > 0.0001) {
      toast.error(t.reservations.validationExceedsBalance);
      return;
    }

    setPaySubmitting(true);
    try {
      await reservationsApi.recordPayment(reservation.id, {
        amount: Number(amountNum.toFixed(2)),
        paymentMethod: payMethod,
        paymentDate: payDate ? new Date(`${payDate}T12:00:00`).toISOString() : undefined,
        transactionReference: payReference.trim() || null,
        notes: payNotes.trim() || null,
      });
      toast.success(t.reservations.paymentRecordedToast);
      setPayOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaySubmitting(false);
    }
  };

  const handleEditSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;

    const totalNum = Number(editTotalAmount);
    if (!Number.isFinite(totalNum) || totalNum <= 0) {
      toast.error(t.reservations.validationTotalPositive);
      return;
    }

    setEditSubmitting(true);
    try {
      await reservationsApi.update(reservation.id, {
        expectedDeliveryDate: editExpectedDate || null,
        totalAmount: Number(totalNum.toFixed(2)),
        notes: editNotes.trim() || null,
      });
      toast.success(t.reservations.updatedToast);
      setEditOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setEditSubmitting(false);
    }
  };

  const handleDeliver = async () => {
    if (!reservation) return;
    setLifecycleLoading(true);
    try {
      await reservationsApi.deliver(reservation.id);
      toast.success(t.reservations.deliveredToast);
      setDeliverOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLifecycleLoading(false);
    }
  };

  const handleCancelReservation = async () => {
    if (!reservation) return;
    setLifecycleLoading(true);
    try {
      await reservationsApi.cancel(reservation.id);
      toast.success(t.reservations.cancelledToast);
      setCancelOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLifecycleLoading(false);
    }
  };

  const handlePaymentStatusAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation || !paymentActionTarget) return;

    setPaymentActionLoading(true);
    try {
      if (paymentActionTarget.mode === "cancel") {
        await reservationsApi.cancelPayment(reservation.id, paymentActionTarget.payment.id, {
          notes: paymentActionReason.trim() || null,
        });
        toast.success(t.reservations.paymentCancelledToast);
      } else {
        await reservationsApi.refundPayment(reservation.id, paymentActionTarget.payment.id, {
          notes: paymentActionReason.trim() || null,
        });
        toast.success(t.reservations.paymentRefundedToast);
      }
      setPaymentActionTarget(null);
      setPaymentActionReason("");
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaymentActionLoading(false);
    }
  };

  const handleDownloadPdf = async () => {
    if (!reservation) return;
    setDownloadingPdf(true);
    try {
      const result = await saveDownloadedFile({
        title: t.reservations.downloadPdf,
        defaultFileName: buildDatedFileName(`reserva-${reservation.id.slice(0, 8)}`, "pdf"),
        mimeType: "application/pdf",
        fetchFile: () => reservationsApi.downloadPdf(reservation.id),
      });
      if (result.status === "saved") {
        toast.success(t.reservations.pdfDownloadedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.reservations.pdfDownloadError);
    } finally {
      setDownloadingPdf(false);
    }
  };

  const canPay =
    reservation !== null &&
    (reservation.status === "PENDING" || reservation.status === "PARTIALLY_PAID") &&
    Number(reservation.outstandingBalance) > 0;
  const canEdit =
    reservation !== null &&
    reservation.status !== "DELIVERED" &&
    reservation.status !== "CANCELLED";
  const canDeliver = reservation !== null && reservation.status === "FULLY_PAID";
  const canCancel =
    reservation !== null &&
    reservation.status !== "DELIVERED" &&
    reservation.status !== "CANCELLED";

  const completionPct = reservation
    ? Math.min(100, Math.max(0, Number(reservation.paymentCompletionPercentage || 0)))
    : 0;

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <div className="no-print mb-4">
        <Link
          href="/reservations"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>{t.reservations.backToReservations}</span>
        </Link>
      </div>

      {!reservationId ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600">
          {t.desktop.missingRecordId}
        </div>
      ) : loading && !reservation ? (
        <LoadingSkeleton rows={6} />
      ) : reservation ? (
        <div className="space-y-6">
          <PageHeader
            title={`${t.reservations.reservationId} #${reservation.id.slice(0, 8).toUpperCase()}`}
            subtitle={`${reservation.customerName} · ${t.reservations.reservationDate}: ${formatDate(
              reservation.reservationDate,
              locale
            )}`}
            actions={
              <div className="no-print flex flex-wrap items-center gap-2">
                {canPay && (
                  <button
                    type="button"
                    onClick={openPaymentModal}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700"
                  >
                    <CreditCard className="h-4 w-4" />
                    <span>{t.reservations.registerPayment}</span>
                  </button>
                )}
                {canDeliver && (
                  <button
                    type="button"
                    onClick={() => setDeliverOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
                  >
                    <PackageCheck className="h-4 w-4" />
                    <span>{t.reservations.markDelivered}</span>
                  </button>
                )}
                {canEdit && (
                  <button
                    type="button"
                    onClick={openEditModal}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Edit3 className="h-4 w-4" />
                    <span>{t.common.edit}</span>
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => void handleDownloadPdf()}
                  disabled={downloadingPdf}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <Download className="h-4 w-4" />
                  <span>{t.reservations.downloadPdf}</span>
                </button>
                <Link
                  href={`/reminders?action=new&customerId=${reservation.customerId}`}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <BellRing className="h-4 w-4" />
                  <span>{t.reservations.sendReminder}</span>
                </Link>
                {canCancel && (
                  <button
                    type="button"
                    onClick={() => setCancelOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100"
                  >
                    <XCircle className="h-4 w-4" />
                    <span>{t.reservations.cancelReservation}</span>
                  </button>
                )}
              </div>
            }
          />

          {/* Customer Info Card */}
          <div className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:flex-row sm:items-center">
            <CustomerAvatar
              customerId={reservation.customerId}
              name={reservation.customerName}
              photo={reservation.customerPhoto}
              updatedAt={customer?.updatedAt || reservation.updatedAt}
              size="lg"
            />
            <div className="grid flex-1 grid-cols-1 gap-3 text-sm sm:grid-cols-4">
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.reservations.customer}
                </p>
                <Link
                  href={`/customers/detail?id=${reservation.customerId}`}
                  className="mt-0.5 block font-semibold text-indigo-600 hover:underline"
                >
                  {reservation.customerName}
                </Link>
                <p className="text-xs text-slate-500">
                  {reservation.customerCpf ? formatCpf(reservation.customerCpf) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.customers.whatsapp}
                </p>
                <p className="mt-0.5 font-medium text-slate-800">
                  {customer ? formatPhone(customer.whatsapp) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.customers.address}
                </p>
                <p className="mt-0.5 font-medium text-slate-800">
                  {customer?.address ? formatAddressLine(customer.address) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.reservations.status}
                </p>
                <div className="mt-1 flex flex-wrap items-center gap-2">
                  <EnumBadge category="reservationStatus" value={reservation.status} />
                  {reservation.expectedDeliveryDate && (
                    <span className="text-xs text-slate-500">
                      {t.reservations.expectedDeliveryDate}:{" "}
                      {formatDate(reservation.expectedDeliveryDate, locale)}
                    </span>
                  )}
                </div>
              </div>
            </div>
          </div>

          {/* KPI Strip */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label={t.reservations.agreedTotal}
              value={formatCurrency(reservation.totalAmount)}
              icon={<CheckCircle2 className="h-5 w-5" />}
              accent="indigo"
            />
            <KpiCard
              label={t.reservations.paidAmount}
              value={formatCurrency(reservation.paidAmount)}
              hint={`${reservation.confirmedPaymentsCount} ${t.reservations.confirmedPayments.toLowerCase()}`}
              icon={<DollarSign className="h-5 w-5" />}
              accent="emerald"
            />
            <KpiCard
              label={t.reservations.outstandingBalance}
              value={formatCurrency(reservation.outstandingBalance)}
              icon={<Wallet className="h-5 w-5" />}
              accent="amber"
            />
            <KpiCard
              label={t.reservations.completionPercentage}
              value={`${completionPct.toFixed(1)}%`}
              icon={<Percent className="h-5 w-5" />}
              accent={completionPct >= 100 ? "emerald" : "indigo"}
            />
          </div>

          {/* Completion Bar & Notes */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-2 flex items-center justify-between text-xs font-semibold text-slate-600">
              <span>{t.reservations.completionPercentage}</span>
              <span className="tabular-nums">
                {formatCurrency(reservation.paidAmount)} / {formatCurrency(reservation.totalAmount)} ({completionPct.toFixed(1)}%)
              </span>
            </div>
            <div className="h-3 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className={`h-full rounded-full transition-all ${
                  completionPct >= 100 ? "bg-emerald-500" : "bg-indigo-600"
                }`}
                style={{ width: `${completionPct}%` }}
              />
            </div>

            {(reservation.notes || reservation.deliveredAt || reservation.cancelledAt) && (
              <div className="mt-4 flex flex-wrap gap-4 border-t border-slate-100 pt-3 text-xs text-slate-600">
                {reservation.notes && (
                  <p>
                    <strong className="text-slate-700">{t.reservations.notes}:</strong> {reservation.notes}
                  </p>
                )}
                {reservation.deliveredAt && (
                  <p>
                    <strong className="text-emerald-700">{t.reservations.deliveredAt}:</strong>{" "}
                    {formatDateTime(reservation.deliveredAt, locale)}
                  </p>
                )}
                {reservation.cancelledAt && (
                  <p>
                    <strong className="text-rose-700">{t.reservations.cancelledAt}:</strong>{" "}
                    {formatDateTime(reservation.cancelledAt, locale)}
                  </p>
                )}
              </div>
            )}
          </div>

          {/* Reserved Items Table */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="mb-4 text-base font-bold text-slate-900">
              {t.reservations.itemsTitle} ({reservation.items.length})
            </h2>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[560px] text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="py-2.5 pr-3">{t.reservations.product}</th>
                    <th className="px-3 py-2.5 text-right">{t.reservations.quantity}</th>
                    <th className="px-3 py-2.5 text-right">{t.reservations.unitPrice}</th>
                    <th className="py-2.5 pl-3 text-right">{t.reservations.catalogTotal}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {reservation.items.map((item) => (
                    <tr key={item.id}>
                      <td className="py-3 pr-3 font-medium text-slate-900">{item.productName}</td>
                      <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                        {item.quantity}
                      </td>
                      <td className="tabular-nums px-3 py-3 text-right text-slate-600">
                        {formatCurrency(item.unitPrice)}
                      </td>
                      <td className="tabular-nums py-3 pl-3 text-right font-semibold text-slate-900">
                        {formatCurrency(Number(item.unitPrice) * item.quantity)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* Flexible Partial Payments History */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-bold text-slate-900">
                {t.reservations.paymentHistory} ({reservation.payments.length})
              </h2>
              {canPay && (
                <button
                  type="button"
                  onClick={openPaymentModal}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                >
                  <CreditCard className="h-3.5 w-3.5" />
                  <span>{t.reservations.registerPayment}</span>
                </button>
              )}
            </div>

            {reservation.payments.length === 0 ? (
              <p className="py-8 text-center text-sm text-slate-500">{t.reservations.noPayments}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[740px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.reservations.paymentDate}</th>
                      <th className="px-3 py-2.5">{t.reservations.paymentMethod}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5">{t.reservations.transactionReference}</th>
                      <th className="px-3 py-2.5">{t.reservations.notes}</th>
                      <th className="px-3 py-2.5 text-right">{t.common.amount}</th>
                      <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {reservation.payments.map((payment) => (
                      <tr key={payment.id} className="hover:bg-slate-50/70">
                        <td className="py-3 pr-3 text-slate-800">
                          {formatDateTime(payment.paymentDate, locale)}
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="paymentMethod" value={payment.paymentMethod} />
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="paymentStatus" value={payment.status} />
                        </td>
                        <td className="px-3 py-3 text-slate-500">
                          {payment.transactionReference || "—"}
                        </td>
                        <td className="px-3 py-3 text-xs text-slate-500">
                          {payment.notes || "—"}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                          {formatCurrency(payment.amount)}
                        </td>
                        <td className="no-print py-3 pl-3 text-right">
                          {payment.status === "CONFIRMED" &&
                            reservation.status !== "DELIVERED" && (
                              <div className="inline-flex items-center gap-1">
                                <button
                                  type="button"
                                  onClick={() =>
                                    setPaymentActionTarget({ payment, mode: "cancel" })
                                  }
                                  title={t.reservations.cancelPayment}
                                  className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                                >
                                  <XCircle className="h-4 w-4" />
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setPaymentActionTarget({ payment, mode: "refund" })
                                  }
                                  title={t.reservations.refundPayment}
                                  className="rounded-lg p-1.5 text-slate-500 hover:bg-amber-50 hover:text-amber-600"
                                >
                                  <RotateCcw className="h-4 w-4" />
                                </button>
                              </div>
                            )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      ) : null}

      {/* Register Payment Modal */}
      <Modal
        open={payOpen}
        onClose={() => setPayOpen(false)}
        title={t.reservations.registerPayment}
        subtitle={
          reservation
            ? `${t.reservations.maxRemaining} ${formatCurrency(reservation.outstandingBalance)}`
            : undefined
        }
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setPayOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="reservation-payment-form"
              disabled={paySubmitting}
              className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50"
            >
              {paySubmitting ? t.common.saving : t.reservations.registerPayment}
            </button>
          </>
        }
      >
        <form id="reservation-payment-form" onSubmit={(e) => void handleRecordPayment(e)} className="space-y-4">
          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <label className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentAmount} (R$) *
              </label>
              {reservation && Number(reservation.outstandingBalance) > 0 && (
                <button
                  type="button"
                  onClick={() => setPayAmount(Number(reservation.outstandingBalance).toFixed(2))}
                  className="text-xs font-semibold text-indigo-600 hover:underline"
                >
                  {t.reservations.payFullRemaining}
                </button>
              )}
            </div>
            <input
              type="number"
              step="0.01"
              min="0.01"
              max={reservation ? Number(reservation.outstandingBalance) : undefined}
              value={payAmount}
              onChange={(e) => setPayAmount(e.target.value)}
              required
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentMethod} *
              </label>
              <select
                value={payMethod}
                onChange={(e) => setPayMethod(e.target.value as PaymentMethod)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                {PAYMENT_METHODS.map((pm) => (
                  <option key={pm} value={pm}>
                    {t.enums.paymentMethod[pm]}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentDate} *
              </label>
              <input
                type="date"
                value={payDate}
                onChange={(e) => setPayDate(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.transactionReference} ({t.common.optional})
            </label>
            <input
              type="text"
              value={payReference}
              onChange={(e) => setPayReference(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.paymentNotes} ({t.common.optional})
            </label>
            <textarea
              rows={2}
              value={payNotes}
              onChange={(e) => setPayNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      {/* Edit Reservation Modal */}
      <Modal
        open={editOpen}
        onClose={() => setEditOpen(false)}
        title={t.reservations.editReservation}
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setEditOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="edit-reservation-form"
              disabled={editSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {editSubmitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="edit-reservation-form" onSubmit={(e) => void handleEditSave(e)} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.agreedTotal} (R$) *
            </label>
            <input
              type="number"
              step="0.01"
              min="0.01"
              value={editTotalAmount}
              onChange={(e) => setEditTotalAmount(e.target.value)}
              required
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.expectedDeliveryDate} ({t.common.optional})
            </label>
            <input
              type="date"
              value={editExpectedDate}
              onChange={(e) => setEditExpectedDate(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.notes} ({t.common.optional})
            </label>
            <textarea
              rows={3}
              value={editNotes}
              onChange={(e) => setEditNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      {/* Cancel / Refund Payment Modal */}
      <Modal
        open={paymentActionTarget !== null}
        onClose={() => {
          setPaymentActionTarget(null);
          setPaymentActionReason("");
        }}
        title={
          paymentActionTarget?.mode === "cancel"
            ? t.reservations.cancelPayment
            : t.reservations.refundPayment
        }
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setPaymentActionTarget(null);
                setPaymentActionReason("");
              }}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="payment-action-form"
              disabled={paymentActionLoading}
              className="rounded-lg bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
            >
              {paymentActionLoading ? t.common.saving : t.common.confirm}
            </button>
          </>
        }
      >
        <form
          id="payment-action-form"
          onSubmit={(e) => void handlePaymentStatusAction(e)}
          className="space-y-3"
        >
          {paymentActionTarget && (
            <p className="text-sm text-slate-600">
              {formatCurrency(paymentActionTarget.payment.amount)} ·{" "}
              {t.enums.paymentMethod[paymentActionTarget.payment.paymentMethod]}
            </p>
          )}
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.paymentActionReason}
            </label>
            <textarea
              rows={2}
              value={paymentActionReason}
              onChange={(e) => setPaymentActionReason(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={deliverOpen}
        onClose={() => setDeliverOpen(false)}
        onConfirm={handleDeliver}
        title={t.reservations.deliverTitle}
        message={t.reservations.deliverMessage}
        confirmLabel={t.reservations.markDelivered}
        variant="primary"
        loading={lifecycleLoading}
      />

      <ConfirmDialog
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        onConfirm={handleCancelReservation}
        title={t.reservations.cancelTitle}
        message={t.reservations.cancelMessage}
        confirmLabel={t.reservations.cancelReservation}
        variant="danger"
        loading={lifecycleLoading}
      />
    </AppShell>
  );
}

export default function ReservationDetailPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={6} />}>
      <ReservationDetailContent />
    </Suspense>
  );
}
