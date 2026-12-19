"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  CheckCircle2,
  CreditCard,
  DollarSign,
  Edit3,
  PackageCheck,
  Percent,
  Plus,
  RotateCcw,
  Trash2,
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
import { PdfShareActions } from "@/components/pdf/PdfShareActions";
import {
  buildWhatsAppDocumentMessage,
  formatProductNamesForMessage,
} from "@/lib/whatsapp-share";
import { customersApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName } from "@/lib/file-saver";
import {
  formatAddressLine,
  formatCpf,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatPhone,
  formatReferenceNumber,
  formatReservationInstallmentLabel,
  formatReservationPaymentLabel,
  toIsoInstantFromLocalInput,
  toLocalDateTimeInputValue,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  PaymentMethod,
  ReservationInstallmentResponse,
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

  // Payment modal state
  const [payOpen, setPayOpen] = useState(false);
  const [payInstallmentId, setPayInstallmentId] = useState("");
  const [payAmount, setPayAmount] = useState("");
  const [payMethod, setPayMethod] = useState<PaymentMethod>("PIX");
  const [payDate, setPayDate] = useState(todayDateInput);
  const [payReference, setPayReference] = useState("");
  const [payNotes, setPayNotes] = useState("");
  const [payCarryForward, setPayCarryForward] = useState(false);
  const [paySubmitting, setPaySubmitting] = useState(false);

  // Add installment modal state
  const [addInstOpen, setAddInstOpen] = useState(false);
  const [addInstAmount, setAddInstAmount] = useState("");
  const [addInstDueDate, setAddInstDueDate] = useState("");
  const [addInstSubmitting, setAddInstSubmitting] = useState(false);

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

  // Refund / delete / correct payment dialogs
  const [refundPaymentTarget, setRefundPaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [deletePaymentTarget, setDeletePaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [paymentActionReason, setPaymentActionReason] = useState("");
  const [paymentActionLoading, setPaymentActionLoading] = useState(false);

  const [correctPaymentTarget, setCorrectPaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [corrInstallmentId, setCorrInstallmentId] = useState("");
  const [corrAmount, setCorrAmount] = useState("");
  const [corrMethod, setCorrMethod] = useState<PaymentMethod>("PIX");
  const [corrDate, setCorrDate] = useState("");
  const [corrReference, setCorrReference] = useState("");
  const [corrNotes, setCorrNotes] = useState("");
  const [corrSubmitting, setCorrSubmitting] = useState(false);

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

  const openPaymentModal = (targetInstallment?: ReservationInstallmentResponse) => {
    if (!reservation) return;
    if (targetInstallment) {
      setPayInstallmentId(targetInstallment.id);
      setPayAmount(Number(targetInstallment.outstandingBalance).toFixed(2));
    } else {
      setPayInstallmentId("");
      setPayAmount("");
    }
    setPayMethod("PIX");
    setPayDate(todayDateInput());
    setPayReference("");
    setPayNotes("");
    setPayCarryForward(false);
    setPayOpen(true);
  };

  const openAddInstallmentModal = () => {
    setAddInstAmount("");
    setAddInstDueDate("");
    setAddInstOpen(true);
  };

  const openCorrectPaymentModal = (payment: ReservationPaymentResponse) => {
    setCorrectPaymentTarget(payment);
    setCorrInstallmentId(payment.reservationInstallmentId || "");
    setCorrAmount(Number(payment.amount).toFixed(2));
    setCorrMethod(payment.paymentMethod);
    setCorrDate(toLocalDateTimeInputValue(payment.paymentDate));
    setCorrReference(payment.transactionReference || "");
    setCorrNotes(payment.notes || "");
  };

  const handleCorrectPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation || !correctPaymentTarget) return;

    const amountNum = Number(corrAmount);
    if (!Number.isFinite(amountNum) || amountNum <= 0) {
      toast.error(t.reservations.validationPaymentPositive);
      return;
    }

    setCorrSubmitting(true);
    try {
      await reservationsApi.deletePayment(reservation.id, correctPaymentTarget.id);
      await reservationsApi.recordPayment(reservation.id, {
        reservationInstallmentId: corrInstallmentId || null,
        amount: Number(amountNum.toFixed(2)),
        paymentMethod: corrMethod,
        paymentDate: toIsoInstantFromLocalInput(corrDate) ?? undefined,
        transactionReference: corrReference.trim() || null,
        notes: corrNotes.trim() || null,
      });
      toast.success(t.reservations.paymentCorrectedToast);
      setCorrectPaymentTarget(null);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      await loadReservation();
    } finally {
      setCorrSubmitting(false);
    }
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
    setPaySubmitting(true);
    try {
      const targetInst = (reservation.installments || []).find((i) => i.id === payInstallmentId);
      const expected = targetInst
        ? Number(targetInst.outstandingBalance)
        : Number(reservation.outstandingBalance);
      const isUnderpayment = amountNum < expected - 0.005;
      await reservationsApi.recordPayment(reservation.id, {
        reservationInstallmentId: payInstallmentId || null,
        amount: Number(amountNum.toFixed(2)),
        paymentMethod: payMethod,
        paymentDate: payDate ? new Date(`${payDate}T12:00:00`).toISOString() : undefined,
        transactionReference: payReference.trim() || null,
        notes: payNotes.trim() || null,
        carryForwardUnderpayment: isUnderpayment ? payCarryForward : false,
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

  const handleAddInstallment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;

    const amountNum = Number(addInstAmount);
    if (!Number.isFinite(amountNum) || amountNum <= 0) {
      toast.error(t.reservations.validationInstallmentAmountPositive);
      return;
    }

    setAddInstSubmitting(true);
    try {
      await reservationsApi.addInstallment(reservation.id, {
        amount: Number(amountNum.toFixed(2)),
        dueDate: addInstDueDate || null,
      });
      toast.success(t.reservations.installmentAddedToast);
      setAddInstOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setAddInstSubmitting(false);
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

  const handleRefundPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation || !refundPaymentTarget) return;

    setPaymentActionLoading(true);
    try {
      await reservationsApi.refundPayment(reservation.id, refundPaymentTarget.id, {
        notes: paymentActionReason.trim() || null,
      });
      toast.success(t.reservations.paymentRefundedToast);
      setRefundPaymentTarget(null);
      setPaymentActionReason("");
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaymentActionLoading(false);
    }
  };

  const handleDeletePayment = async () => {
    if (!reservation || !deletePaymentTarget) return;

    setPaymentActionLoading(true);
    try {
      await reservationsApi.deletePayment(reservation.id, deletePaymentTarget.id);
      toast.success(t.reservations.paymentDeletedToast);
      setDeletePaymentTarget(null);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaymentActionLoading(false);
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
            title={`${t.reservations.reservationId} ${formatReferenceNumber(
              reservation.reservationNumber,
              reservation.id
            )}`}
            subtitle={`${reservation.customerName} · ${t.reservations.reservationDate}: ${formatDate(
              reservation.reservationDate,
              locale
            )}`}
            actions={
              <div className="no-print flex flex-wrap items-center gap-2">
                {canPay && (
                  <button
                    type="button"
                    onClick={() => openPaymentModal()}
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
                <PdfShareActions
                  customerPhone={customer?.whatsapp}
                  documentTitle={t.reservations.downloadPdf}
                  defaultFileName={buildDatedFileName(`reserva-${reservation.id.slice(0, 8)}`, "pdf")}
                  fetchPdf={() => reservationsApi.downloadPdf(reservation.id)}
                  buildMessage={(file) =>
                    buildWhatsAppDocumentMessage({
                      templateWithProducts: t.whatsappShare.reservationMessage,
                      templateWithoutProducts: t.whatsappShare.reservationMessageFallback,
                      customerName: customer?.name || reservation.customerName,
                      products: formatProductNamesForMessage(
                        reservation.items,
                        t.whatsappShare.productConjunction
                      ),
                      ref: formatReferenceNumber(reservation.reservationNumber, reservation.id),
                      fileName: file,
                    })
                  }
                  onSavedToast={t.reservations.pdfDownloadedToast}
                  onErrorToast={t.reservations.pdfDownloadError}
                />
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

          {/* Reservation Installments */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-bold text-slate-900">
                {t.reservations.installmentsTitle} ({(reservation.installments || []).length})
              </h2>
              {reservation.status !== "DELIVERED" && reservation.status !== "CANCELLED" && (
                <button
                  type="button"
                  onClick={openAddInstallmentModal}
                  className="no-print inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                >
                  <Plus className="h-3.5 w-3.5" />
                  <span>{t.reservations.addInstallment}</span>
                </button>
              )}
            </div>

            {!reservation.installments || reservation.installments.length === 0 ? (
              <p className="py-6 text-center text-sm text-slate-500">
                {t.reservations.noInstallmentsYet}
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.installments.installmentNumber}</th>
                      <th className="px-3 py-2.5">{t.installments.dueDate}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.originalAmount}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.paidAmount}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.outstandingBalance}</th>
                      <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {reservation.installments.map((inst) => (
                      <tr key={inst.id} className="hover:bg-slate-50/70">
                        <td className="py-3 pr-3 font-semibold text-slate-900">
                          {formatReservationInstallmentLabel(
                            {
                              reservationNumber:
                                inst.reservationNumber ?? reservation.reservationNumber,
                              reservationId: reservation.id,
                              installmentNumber: inst.installmentNumber,
                              totalInstallments:
                                inst.totalInstallments ?? reservation.installments?.length,
                            },
                            locale
                          )}
                        </td>
                        <td className="px-3 py-3 text-slate-600">
                          {inst.dueDate ? formatDate(inst.dueDate, locale) : "—"}
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="installmentStatus" value={inst.status} />
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                          {formatCurrency(inst.amount)}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-emerald-700">
                          {formatCurrency(inst.paidAmount)}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                          {formatCurrency(inst.outstandingBalance)}
                        </td>
                        <td className="no-print py-3 pl-3 text-right">
                          {reservation.status !== "DELIVERED" &&
                            reservation.status !== "CANCELLED" &&
                            Number(inst.outstandingBalance) > 0 && (
                              <button
                                type="button"
                                onClick={() => openPaymentModal(inst)}
                                className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                              >
                                <CreditCard className="h-3.5 w-3.5" />
                                <span>{t.reservations.payInstallment}</span>
                              </button>
                            )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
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
                  onClick={() => openPaymentModal()}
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
                <table className="w-full min-w-[780px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.payments.paymentSequence}</th>
                      <th className="px-3 py-2.5">{t.payments.installmentColumn}</th>
                      <th className="px-3 py-2.5">{t.reservations.paymentDate}</th>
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
                        <td className="tabular-nums py-3 pr-3 font-semibold text-indigo-700">
                          {payment.paymentNumber != null
                            ? formatReservationPaymentLabel(
                                {
                                  reservationNumber:
                                    payment.reservationNumber ?? reservation.reservationNumber,
                                  reservationId: reservation.id,
                                  paymentNumber: payment.paymentNumber,
                                  expectedPayments: payment.expectedPayments,
                                },
                                locale
                              )
                            : "—"}
                        </td>
                        <td className="px-3 py-3 font-medium text-slate-800">
                          {payment.installmentNumber != null
                            ? formatReservationInstallmentLabel(
                                {
                                  reservationNumber:
                                    payment.reservationNumber ?? reservation.reservationNumber,
                                  reservationId: reservation.id,
                                  installmentNumber: payment.installmentNumber,
                                  totalInstallments:
                                    payment.totalInstallments ?? reservation.installments?.length,
                                },
                                locale
                              )
                            : t.reservations.unassignedPayment}
                        </td>
                        <td className="px-3 py-3 text-slate-700">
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
                          {reservation.status !== "DELIVERED" &&
                            reservation.status !== "CANCELLED" && (
                              <div className="inline-flex items-center gap-1">
                                {payment.status === "CONFIRMED" && (
                                  <button
                                    type="button"
                                    onClick={() => openCorrectPaymentModal(payment)}
                                    title={t.reservations.correctPayment}
                                    className="rounded-lg p-1.5 text-slate-500 hover:bg-indigo-50 hover:text-indigo-600"
                                  >
                                    <Edit3 className="h-4 w-4" />
                                  </button>
                                )}
                                <button
                                  type="button"
                                  onClick={() => setDeletePaymentTarget(payment)}
                                  title={t.reservations.deletePayment}
                                  className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                                >
                                  <Trash2 className="h-4 w-4" />
                                </button>
                                {payment.status === "CONFIRMED" && (
                                  <button
                                    type="button"
                                    onClick={() => setRefundPaymentTarget(payment)}
                                    title={t.reservations.refundPayment}
                                    className="rounded-lg p-1.5 text-slate-500 hover:bg-amber-50 hover:text-amber-600"
                                  >
                                    <RotateCcw className="h-4 w-4" />
                                  </button>
                                )}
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
      {(() => {
        const selectedTargetInstallment = (reservation?.installments || []).find(
          (i) => i.id === payInstallmentId
        );
        const modalMaxPayable = selectedTargetInstallment
          ? Number(selectedTargetInstallment.outstandingBalance)
          : reservation
            ? Number(reservation.outstandingBalance)
            : 0;

        return (
          <Modal
            open={payOpen}
            onClose={() => setPayOpen(false)}
            title={t.reservations.registerPayment}
            subtitle={
              reservation
                ? `${t.reservations.maxRemaining} ${formatCurrency(modalMaxPayable)}`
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
            <form
              id="reservation-payment-form"
              onSubmit={(e) => void handleRecordPayment(e)}
              className="space-y-4"
            >
              {reservation?.installments && reservation.installments.length > 0 && (
                <div>
                  <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                    {t.reservations.targetInstallment}
                  </label>
                  <select
                    value={payInstallmentId}
                    onChange={(e) => {
                      const nextId = e.target.value;
                      setPayInstallmentId(nextId);
                      const chosen = (reservation.installments || []).find((i) => i.id === nextId);
                      if (chosen) {
                        setPayAmount(Number(chosen.outstandingBalance).toFixed(2));
                      }
                    }}
                    className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
                  >
                    <option value="">{t.reservations.unassignedPayment}</option>
                    {reservation.installments.map((inst) => (
                      <option
                        key={inst.id}
                        value={inst.id}
                        disabled={Number(inst.outstandingBalance) <= 0}
                      >
                        {formatReservationInstallmentLabel(
                          {
                            reservationNumber:
                              inst.reservationNumber ?? reservation.reservationNumber,
                            reservationId: reservation.id,
                            installmentNumber: inst.installmentNumber,
                            totalInstallments:
                              inst.totalInstallments ?? reservation.installments?.length,
                          },
                          locale
                        )}{" "}
                        ({formatCurrency(inst.outstandingBalance)})
                      </option>
                    ))}
                  </select>
                </div>
              )}

              <div>
                <div className="mb-1.5 flex items-center justify-between">
                  <label className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                    {t.reservations.paymentAmount} (R$) *
                  </label>
                  {reservation && modalMaxPayable > 0 && (
                    <button
                      type="button"
                      onClick={() => setPayAmount(modalMaxPayable.toFixed(2))}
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
                  value={payAmount}
                  onChange={(e) => setPayAmount(e.target.value)}
                  required
                  className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
                />
                {(() => {
                  const amt = Number(payAmount);
                  if (!Number.isFinite(amt) || amt <= 0) return null;
                  const diff = amt - modalMaxPayable;
                  if (diff > 0.005) {
                    return (
                      <div className="mt-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs text-emerald-900">
                        <p className="font-semibold">{t.reconciliation.overpaymentTitle}</p>
                        <p className="mt-0.5 text-emerald-800">
                          {t.reconciliation.overpaymentHint.replace(
                            "{amount}",
                            formatCurrency(diff)
                          )}
                        </p>
                      </div>
                    );
                  }
                  if (diff < -0.005) {
                    return (
                      <div className="mt-2 space-y-2 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
                        <div>
                          <p className="font-semibold">{t.reconciliation.underpaymentTitle}</p>
                          <p className="mt-0.5 text-amber-800">
                            {t.reconciliation.underpaymentHint.replace(
                              "{amount}",
                              formatCurrency(Math.abs(diff))
                            )}
                          </p>
                        </div>
                        {payInstallmentId ? (
                          <label className="flex cursor-pointer items-center gap-2 font-medium text-amber-950">
                            <input
                              type="checkbox"
                              checked={payCarryForward}
                              onChange={(e) => setPayCarryForward(e.target.checked)}
                              className="h-4 w-4 rounded border-amber-400 text-indigo-600 focus:ring-indigo-500"
                            />
                            <span>{t.reconciliation.carryForwardLabel}</span>
                          </label>
                        ) : null}
                      </div>
                    );
                  }
                  return null;
                })()}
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
        );
      })()}

      {/* Add Installment Modal */}
      <Modal
        open={addInstOpen}
        onClose={() => setAddInstOpen(false)}
        title={t.reservations.addInstallmentTitle}
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setAddInstOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="add-reservation-installment-form"
              disabled={addInstSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {addInstSubmitting ? t.common.saving : t.reservations.addInstallment}
            </button>
          </>
        }
      >
        <form
          id="add-reservation-installment-form"
          onSubmit={(e) => void handleAddInstallment(e)}
          className="space-y-4"
        >
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.installmentAmount} (R$) *
            </label>
            <input
              type="number"
              step="0.01"
              min="0.01"
              value={addInstAmount}
              onChange={(e) => setAddInstAmount(e.target.value)}
              required
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.installmentDueDateOptional}
            </label>
            <input
              type="date"
              value={addInstDueDate}
              onChange={(e) => setAddInstDueDate(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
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

      {/* Refund Payment Modal */}
      <Modal
        open={refundPaymentTarget !== null}
        onClose={() => {
          setRefundPaymentTarget(null);
          setPaymentActionReason("");
        }}
        title={t.reservations.refundPayment}
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setRefundPaymentTarget(null);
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
              className="rounded-lg bg-amber-600 px-4 py-2 text-sm font-semibold text-white hover:bg-amber-700 disabled:opacity-50"
            >
              {paymentActionLoading ? t.common.saving : t.common.confirm}
            </button>
          </>
        }
      >
        <form
          id="payment-action-form"
          onSubmit={(e) => void handleRefundPayment(e)}
          className="space-y-3"
        >
          {refundPaymentTarget && (
            <p className="text-sm text-slate-600">
              {formatCurrency(refundPaymentTarget.amount)} ·{" "}
              {t.enums.paymentMethod[refundPaymentTarget.paymentMethod]}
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

      {/* Correct Reservation Payment Modal */}
      <Modal
        open={Boolean(correctPaymentTarget)}
        onClose={() => !corrSubmitting && setCorrectPaymentTarget(null)}
        title={t.reservations.correctPaymentTitle}
        subtitle={
          correctPaymentTarget && reservation
            ? `${formatReservationPaymentLabel(
                {
                  reservationNumber:
                    correctPaymentTarget.reservationNumber ?? reservation.reservationNumber,
                  reservationId: reservation.id,
                  paymentNumber: correctPaymentTarget.paymentNumber,
                  expectedPayments: correctPaymentTarget.expectedPayments,
                },
                locale
              )} · ${t.reservations.correctPaymentSubtitle}`
            : t.reservations.correctPaymentSubtitle
        }
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setCorrectPaymentTarget(null)}
              disabled={corrSubmitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="correct-reservation-payment-form"
              disabled={corrSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {corrSubmitting ? t.common.saving : t.reservations.deleteAndReregister}
            </button>
          </>
        }
      >
        <form
          id="correct-reservation-payment-form"
          onSubmit={(e) => void handleCorrectPayment(e)}
          className="space-y-4"
        >
          {reservation?.installments && reservation.installments.length > 0 && (
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.targetInstallment}
              </label>
              <select
                value={corrInstallmentId}
                onChange={(e) => setCorrInstallmentId(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                <option value="">{t.reservations.unassignedPayment}</option>
                {reservation.installments.map((inst) => (
                  <option key={inst.id} value={inst.id}>
                    {formatReservationInstallmentLabel(
                      {
                        reservationNumber:
                          inst.reservationNumber ?? reservation.reservationNumber,
                        reservationId: reservation.id,
                        installmentNumber: inst.installmentNumber,
                        totalInstallments:
                          inst.totalInstallments ?? reservation.installments?.length,
                      },
                      locale
                    )}{" "}
                    ({formatCurrency(inst.amount)})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentAmount} (R$) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                required
                value={corrAmount}
                onChange={(e) => setCorrAmount(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentMethod} *
              </label>
              <select
                value={corrMethod}
                onChange={(e) => setCorrMethod(e.target.value as PaymentMethod)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                {PAYMENT_METHODS.map((pm) => (
                  <option key={pm} value={pm}>
                    {t.enums.paymentMethod[pm]}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentDate}
              </label>
              <input
                type="datetime-local"
                value={corrDate}
                onChange={(e) => setCorrDate(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.transactionReference} ({t.common.optional})
              </label>
              <input
                type="text"
                maxLength={150}
                value={corrReference}
                onChange={(e) => setCorrReference(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.paymentNotes} ({t.common.optional})
            </label>
            <textarea
              rows={2}
              value={corrNotes}
              onChange={(e) => setCorrNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={deletePaymentTarget !== null}
        onClose={() => !paymentActionLoading && setDeletePaymentTarget(null)}
        onConfirm={handleDeletePayment}
        title={t.reservations.deletePaymentTitle}
        message={t.reservations.deletePaymentMessage}
        confirmLabel={t.reservations.deletePayment}
        variant="danger"
        loading={paymentActionLoading}
      />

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
