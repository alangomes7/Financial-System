"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  CalendarClock,
  Check,
  CreditCard,
  Edit3,
  Printer,
  Trash2,
  XCircle,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import {
  PasswordConfirmDialog,
  type PasswordConfirmPayload,
} from "@/components/ui/PasswordConfirmDialog";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { PdfShareActions } from "@/components/pdf/PdfShareActions";
import {
  buildWhatsAppDocumentMessage,
  formatProductNamesForMessage,
} from "@/lib/whatsapp-share";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { customersApi, installmentsApi, paymentsApi, salesApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName } from "@/lib/file-saver";
import {
  formatCpf,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatReferenceNumber,
  formatSaleInstallmentLabel,
  formatSalePaymentLabel,
} from "@/lib/format";
import {
  applyPaymentDayToDateString,
  calculateMonthlyDueDate,
  extractDayOfMonth,
  isValidPaymentDay,
  MAX_PAYMENT_DAY,
  MIN_PAYMENT_DAY,
} from "@/lib/installment-schedule";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CustomerResponse, InstallmentResponse, PaymentResponse, SaleResponse } from "@/types/api";

const PAYMENT_DAY_OPTIONS = Array.from(
  { length: MAX_PAYMENT_DAY - MIN_PAYMENT_DAY + 1 },
  (_, idx) => MIN_PAYMENT_DAY + idx
);

function SaleDetailContent() {
  const searchParams = useSearchParams();
  const saleId = searchParams.get("id") || "";
  const { locale, t } = useLocale();
  const toast = useToast();

  const [sale, setSale] = useState<SaleResponse | null>(null);
  const [salePayments, setSalePayments] = useState<PaymentResponse[]>([]);
  const [customer, setCustomer] = useState<CustomerResponse | null>(null);
  const [loading, setLoading] = useState(true);

  const [deletePaymentTarget, setDeletePaymentTarget] = useState<PaymentResponse | null>(null);
  const [deletingPayment, setDeletingPayment] = useState(false);

  const [confirmOpen, setConfirmOpen] = useState(false);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [actionLoading, setActionLoading] = useState(false);
  const [payTarget, setPayTarget] = useState<PayableInstallmentTarget | null>(null);

  const [editInstTarget, setEditInstTarget] = useState<InstallmentResponse | null>(null);
  const [editDueDateValue, setEditDueDateValue] = useState("");
  const [savingDueDate, setSavingDueDate] = useState(false);

  const [recalcOpen, setRecalcOpen] = useState(false);
  const [recalcFirstDueDate, setRecalcFirstDueDate] = useState("");
  const [recalcPaymentDay, setRecalcPaymentDay] = useState(15);
  const [savingRecalc, setSavingRecalc] = useState(false);

  const loadSale = useCallback(async () => {
    if (!saleId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    try {
      const [s, pList] = await Promise.all([
        salesApi.get(saleId),
        paymentsApi.list({ saleId }).catch(() => [] as PaymentResponse[]),
      ]);
      setSale(s);
      setSalePayments(pList);
      try {
        const c = await customersApi.get(s.customerId);
        setCustomer(c);
      } catch {
        setCustomer(null);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [saleId, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadSale();
  }, [loadSale]);

  const handleConfirm = async () => {
    if (!sale) return;
    setActionLoading(true);
    try {
      await salesApi.confirm(sale.id);
      toast.success(t.sales.confirmedToast);
      setConfirmOpen(false);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActionLoading(false);
    }
  };

  const handleCancel = async (payload: PasswordConfirmPayload) => {
    if (!sale) return;
    setActionLoading(true);
    try {
      await salesApi.cancel(sale.id, {
        password: payload.password,
        reason: payload.reason || null,
        excludePendingPayments: payload.excludePendingPayments,
      });
      toast.success(t.sales.cancelledToast);
      setCancelOpen(false);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActionLoading(false);
    }
  };

  const openInstallmentEditModal = (inst: InstallmentResponse) => {
    setEditInstTarget(inst);
    setEditDueDateValue(inst.dueDate);
  };

  const handleSaveSingleDueDate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editInstTarget || !editDueDateValue) return;
    setSavingDueDate(true);
    try {
      await installmentsApi.updateDueDate(editInstTarget.id, {
        dueDate: editDueDateValue,
      });
      toast.success(t.installments.dueDateUpdatedToast);
      setEditInstTarget(null);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingDueDate(false);
    }
  };

  const handleDeleteSalePayment = async () => {
    if (!deletePaymentTarget) return;
    setDeletingPayment(true);
    try {
      await paymentsApi.delete(deletePaymentTarget.id);
      toast.success(t.payments.paymentDeletedToast);
      setDeletePaymentTarget(null);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeletingPayment(false);
    }
  };

  const openInstallments =
    sale?.installments.filter((inst) => Number(inst.outstandingBalance) > 0) || [];

  const openRecalculateModal = () => {
    if (!sale || openInstallments.length === 0) return;
    const firstOpen = openInstallments[0];
    const detectedDay =
      sale.paymentDay ?? extractDayOfMonth(firstOpen.dueDate) ?? 15;
    const safeDay = isValidPaymentDay(detectedDay) ? detectedDay : 15;
    setRecalcPaymentDay(safeDay);
    setRecalcFirstDueDate(applyPaymentDayToDateString(firstOpen.dueDate, safeDay));
    setRecalcOpen(true);
  };

  const handleRecalcFirstDateChange = (nextDate: string) => {
    setRecalcFirstDueDate(nextDate);
    const day = extractDayOfMonth(nextDate);
    if (day !== null && isValidPaymentDay(day)) {
      setRecalcPaymentDay(day);
    }
  };

  const handleRecalcPaymentDayChange = (nextDay: number) => {
    if (!isValidPaymentDay(nextDay)) return;
    setRecalcPaymentDay(nextDay);
    setRecalcFirstDueDate((prev) => applyPaymentDayToDateString(prev, nextDay));
  };

  const recalcFirstDay = extractDayOfMonth(recalcFirstDueDate);
  const hasInvalidRecalcDay =
    recalcFirstDay !== null && !isValidPaymentDay(recalcFirstDay);

  const handleSaveRecalculatedSchedule = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!sale || hasInvalidRecalcDay || !isValidPaymentDay(recalcPaymentDay)) {
      toast.error(t.sales.paymentDayInvalid);
      return;
    }
    setSavingRecalc(true);
    try {
      await salesApi.recalculateSchedule(sale.id, {
        firstDueDate: recalcFirstDueDate,
        paymentDay: recalcPaymentDay,
      });
      toast.success(t.installments.scheduleRecalculatedToast);
      setRecalcOpen(false);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingRecalc(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <div className="no-print mb-4">
        <Link
          href="/sales"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>{t.common.back}</span>
        </Link>
      </div>

      {!saleId ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600">
          {t.desktop.missingRecordId}
        </div>
      ) : loading && !sale ? (
        <LoadingSkeleton rows={5} />
      ) : sale ? (
        <div className="space-y-6">
          <PageHeader
            title={`${t.sales.saleDetailTitle} ${formatReferenceNumber(sale.saleNumber, sale.id)}`}
            subtitle={`${t.sales.saleDate}: ${formatDateTime(sale.saleDate, locale)}${
              customer ? ` · ${customer.name} (${formatCpf(customer.cpf)})` : ""
            }`}
            actions={
              <>
                <EnumBadge category="saleStatus" value={sale.status} />
                <EnumBadge category="saleFinancialStatus" value={sale.financialStatus} />
                <button
                  type="button"
                  onClick={() => window.print()}
                  className="no-print inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Printer className="h-4 w-4" />
                  <span>{t.sales.printPdf}</span>
                </button>
                <PdfShareActions
                  customerPhone={customer?.whatsapp}
                  documentTitle={t.sales.downloadPdf}
                  defaultFileName={buildDatedFileName(`resumo-venda-${sale.id.slice(0, 8)}`, "pdf")}
                  fetchPdf={() => salesApi.downloadSalePdf(sale.id)}
                  buildMessage={(file) =>
                    buildWhatsAppDocumentMessage({
                      templateWithProducts: t.whatsappShare.saleMessage,
                      templateWithoutProducts: t.whatsappShare.saleMessageFallback,
                      customerName: customer?.name || "",
                      products: formatProductNamesForMessage(
                        sale.items,
                        t.whatsappShare.productConjunction
                      ),
                      ref: formatReferenceNumber(sale.saleNumber, sale.id),
                      fileName: file,
                    })
                  }
                  onSavedToast={t.sales.pdfDownloadedToast}
                />
                {sale.status === "DRAFT" && (
                  <button
                    type="button"
                    onClick={() => setConfirmOpen(true)}
                    className="no-print inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700"
                  >
                    <Check className="h-4 w-4" />
                    <span>{t.sales.confirmSale}</span>
                  </button>
                )}
                {sale.status !== "CANCELLED" && (
                  <span
                    title={
                      Number(sale.paidAmount) > 0
                        ? t.sales.cancelBlockedConfirmedPayments
                        : undefined
                    }
                  >
                    <button
                      type="button"
                      onClick={() => setCancelOpen(true)}
                      disabled={Number(sale.paidAmount) > 0}
                      className="no-print inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100 disabled:cursor-not-allowed disabled:opacity-50"
                    >
                      <XCircle className="h-4 w-4" />
                      <span>{t.sales.cancelSale}</span>
                    </button>
                  </span>
                )}
              </>
            }
          />

          {customer && (
            <div className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-3.5 text-sm">
              <CustomerAvatar
                customerId={customer.id}
                name={customer.name}
                photo={customer.photo}
                updatedAt={customer.updatedAt}
                size="md"
              />
              <div>
                <Link
                  href={`/customers/detail?id=${customer.id}`}
                  className="font-semibold text-slate-900 hover:text-indigo-600"
                >
                  {customer.name}
                </Link>
                <p className="text-xs text-slate-500">CPF: {formatCpf(customer.cpf)}</p>
              </div>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label={t.sales.totalAmount}
              value={formatCurrency(sale.totalAmount)}
              accent="indigo"
            />
            <KpiCard
              label={t.sales.discount}
              value={formatCurrency(sale.discountAmount)}
              accent="slate"
            />
            <KpiCard
              label={t.sales.paidAmount}
              value={formatCurrency(sale.paidAmount)}
              accent="emerald"
            />
            <KpiCard
              label={t.sales.outstanding}
              value={formatCurrency(sale.outstandingBalance)}
              accent="amber"
            />
          </div>

          {sale.notes && (
            <div className="rounded-2xl border border-slate-200 bg-white px-5 py-3.5 text-sm text-slate-600">
              <span className="font-semibold text-slate-800">{t.common.notes}: </span>
              {sale.notes}
            </div>
          )}

          {/* Sale Items */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="mb-4 text-base font-bold text-slate-900">
              {t.sales.itemsTitle} ({sale.items.length})
            </h2>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[480px] text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="py-2.5 pr-3">{t.products.productName}</th>
                    <th className="px-3 py-2.5 text-right">{t.sales.qty}</th>
                    <th className="px-3 py-2.5 text-right">
                      {t.sales.unitPriceSnapshot}
                    </th>
                    <th className="py-2.5 pl-3 text-right">{t.sales.subtotal}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {sale.items.map((item) => (
                    <tr key={item.id}>
                      <td className="py-3 pr-3 font-medium text-slate-900">
                        {item.productName}
                      </td>
                      <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                        {item.quantity}
                      </td>
                      <td className="tabular-nums px-3 py-3 text-right text-slate-600">
                        {formatCurrency(item.unitPrice)}
                      </td>
                      <td className="tabular-nums py-3 pl-3 text-right font-semibold text-slate-900">
                        {formatCurrency(item.subtotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* Installments */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2.5">
                <h2 className="text-base font-bold text-slate-900">
                  {t.sales.installmentsTitle} ({sale.installments.length})
                </h2>
                {sale.paymentDay != null && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                    <CalendarClock className="h-3.5 w-3.5" />
                    <span>
                      {t.sales.paymentDayLabel} {String(sale.paymentDay).padStart(2, "0")}
                    </span>
                  </span>
                )}
              </div>
              {sale.status !== "CANCELLED" && openInstallments.length > 0 && (
                <button
                  type="button"
                  onClick={openRecalculateModal}
                  className="no-print inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <CalendarClock className="h-3.5 w-3.5 text-indigo-600" />
                  <span>{t.installments.recalculateSchedule}</span>
                </button>
              )}
            </div>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[640px] text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="py-2.5 pr-3">{t.installments.installmentNumber}</th>
                    <th className="px-3 py-2.5">{t.installments.dueDate}</th>
                    <th className="px-3 py-2.5">{t.common.status}</th>
                    <th className="px-3 py-2.5 text-right">
                      {t.installments.originalAmount}
                    </th>
                    <th className="px-3 py-2.5 text-right">
                      {t.installments.paidAmount}
                    </th>
                    <th className="px-3 py-2.5 text-right">
                      {t.installments.outstandingBalance}
                    </th>
                    <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {sale.installments.map((inst) => (
                    <tr key={inst.id} className="hover:bg-slate-50/70">
                      <td className="tabular-nums py-3 pr-3 font-semibold text-slate-900">
                        {formatSaleInstallmentLabel(
                          {
                            saleNumber: inst.saleNumber ?? sale.saleNumber,
                            saleId: inst.saleId || sale.id,
                            installmentNumber: inst.installmentNumber,
                            totalInstallments:
                              inst.totalInstallments ?? sale.installments.length,
                          },
                          locale
                        )}
                      </td>
                      <td className="px-3 py-3 text-slate-700">
                        {formatDate(inst.dueDate, locale)}
                      </td>
                      <td className="px-3 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <EnumBadge category="installmentStatus" value={inst.status} />
                          {inst.overdue && inst.status === "PARTIALLY_PAID" && (
                            <StatusBadge label={t.sales.overdueTag} tone="danger" />
                          )}
                        </div>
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
                      <td className="no-print py-3 pl-3">
                        <div className="flex items-center justify-end gap-1.5">
                          {sale.status !== "CANCELLED" && (
                            <button
                              type="button"
                              onClick={() => openInstallmentEditModal(inst)}
                              title={t.installments.editDueDate}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                            >
                              <Edit3 className="h-3.5 w-3.5" />
                            </button>
                          )}
                          {sale.status !== "CANCELLED" &&
                            Number(inst.outstandingBalance) > 0 && (
                              <button
                                type="button"
                                onClick={() =>
                                  setPayTarget({
                                    installmentId: inst.id,
                                    installmentNumber: inst.installmentNumber,
                                    installmentLabel: formatSaleInstallmentLabel(
                                      {
                                        saleNumber: inst.saleNumber ?? sale.saleNumber,
                                        saleId: inst.saleId || sale.id,
                                        installmentNumber: inst.installmentNumber,
                                        totalInstallments:
                                          inst.totalInstallments ?? sale.installments.length,
                                      },
                                      locale
                                    ),
                                    outstandingBalance: inst.outstandingBalance,
                                    customerName: customer?.name,
                                  })
                                }
                                className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                              >
                                <CreditCard className="h-3.5 w-3.5" />
                                <span>{t.sales.registerPayment}</span>
                              </button>
                            )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* Sale Payments History */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="mb-4 text-base font-bold text-slate-900">
              {t.payments.paymentsHistoryTitle} ({salePayments.length})
            </h2>
            {salePayments.length === 0 ? (
              <p className="py-6 text-center text-sm text-slate-500">
                {t.payments.noPaymentsRecorded}
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.payments.paymentSequence}</th>
                      <th className="px-3 py-2.5">{t.installments.installmentNumber}</th>
                      <th className="px-3 py-2.5">{t.payments.paymentDate}</th>
                      <th className="px-3 py-2.5">{t.payments.paymentMethod}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5">{t.payments.transactionReference}</th>
                      <th className="px-3 py-2.5 text-right">{t.common.amount}</th>
                      <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {salePayments.map((payment) => {
                      const instObj = sale.installments.find(
                        (i) => i.id === payment.installmentId
                      );
                      return (
                        <tr key={payment.id} className="hover:bg-slate-50/70">
                          <td className="tabular-nums py-3 pr-3 font-semibold text-indigo-700">
                            {payment.paymentNumber != null
                              ? formatSalePaymentLabel(
                                  {
                                    saleNumber: payment.saleNumber ?? sale.saleNumber,
                                    saleId: payment.saleId || sale.id,
                                    paymentNumber: payment.paymentNumber,
                                    expectedPayments: payment.expectedPayments,
                                  },
                                  locale
                                )
                              : "—"}
                          </td>
                          <td className="tabular-nums px-3 py-3 font-medium text-slate-800">
                            {instObj
                              ? formatSaleInstallmentLabel(
                                  {
                                    saleNumber: payment.saleNumber ?? sale.saleNumber,
                                    saleId: payment.saleId || sale.id,
                                    installmentNumber:
                                      payment.installmentNumber ?? instObj.installmentNumber,
                                    totalInstallments:
                                      payment.totalInstallments ?? sale.installments.length,
                                  },
                                  locale
                                )
                              : payment.installmentNumber != null
                                ? formatSaleInstallmentLabel(
                                    {
                                      saleNumber: payment.saleNumber ?? sale.saleNumber,
                                      saleId: payment.saleId || sale.id,
                                      installmentNumber: payment.installmentNumber,
                                      totalInstallments:
                                        payment.totalInstallments ?? sale.installments.length,
                                    },
                                    locale
                                  )
                                : "—"}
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
                          <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                            {formatCurrency(payment.amount)}
                          </td>
                          <td className="no-print py-3 pl-3 text-right">
                            {sale.status !== "CANCELLED" && (
                              <button
                                type="button"
                                onClick={() => setDeletePaymentTarget(payment)}
                                title={t.payments.deletePayment}
                                className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-100"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                                <span>{t.common.delete}</span>
                              </button>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      ) : null}

      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        onConfirm={handleConfirm}
        title={t.sales.confirmSaleTitle}
        message={t.sales.confirmSaleMessage}
        confirmLabel={t.sales.confirmSale}
        variant="primary"
        loading={actionLoading}
      />

      <PasswordConfirmDialog
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        onConfirm={handleCancel}
        title={t.sales.cancelSaleTitle}
        message={t.sales.cancelSaleMessage}
        confirmLabel={t.sales.cancelSale}
        loading={actionLoading}
      />

      <RegisterPaymentModal
        target={payTarget}
        onClose={() => setPayTarget(null)}
        onSuccess={loadSale}
      />

      {/* Single Installment Due Date Edit Modal */}
      <Modal
        open={editInstTarget !== null}
        onClose={() => setEditInstTarget(null)}
        title={t.installments.editDueDateTitle}
        subtitle={
          editInstTarget
            ? formatSaleInstallmentLabel(
                {
                  saleNumber: editInstTarget.saleNumber ?? sale?.saleNumber,
                  saleId: editInstTarget.saleId || sale?.id,
                  installmentNumber: editInstTarget.installmentNumber,
                  totalInstallments:
                    editInstTarget.totalInstallments ?? sale?.installments.length,
                },
                locale
              )
            : undefined
        }
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setEditInstTarget(null)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="edit-single-due-date-form"
              disabled={savingDueDate}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {savingDueDate ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form
          id="edit-single-due-date-form"
          onSubmit={(e) => void handleSaveSingleDueDate(e)}
          className="space-y-3"
        >
          <p className="text-xs text-slate-500">{t.installments.editDueDateHint}</p>
          <FormField label={t.installments.dueDate} required>
            <input
              type="date"
              required
              value={editDueDateValue}
              onChange={(e) => setEditDueDateValue(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>

      {/* Explicit Schedule Recalculation Modal */}
      <Modal
        open={recalcOpen}
        onClose={() => setRecalcOpen(false)}
        title={t.installments.recalculateScheduleTitle}
        subtitle={t.installments.recalculateScheduleSubtitle}
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setRecalcOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="recalculate-schedule-form"
              disabled={savingRecalc || hasInvalidRecalcDay}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {savingRecalc ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form
          id="recalculate-schedule-form"
          onSubmit={(e) => void handleSaveRecalculatedSchedule(e)}
          className="space-y-4"
        >
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField
              label={t.installments.firstOpenDueDate}
              error={hasInvalidRecalcDay ? t.sales.paymentDayInvalid : undefined}
              required
            >
              <input
                type="date"
                required
                value={recalcFirstDueDate}
                onChange={(e) => handleRecalcFirstDateChange(e.target.value)}
                className={inputClassName}
              />
            </FormField>
            <FormField label={t.sales.paymentDay} required>
              <select
                value={recalcPaymentDay}
                onChange={(e) => handleRecalcPaymentDayChange(Number(e.target.value))}
                className={inputClassName}
              >
                {PAYMENT_DAY_OPTIONS.map((day) => (
                  <option key={day} value={day}>
                    {t.sales.paymentDayOption} {String(day).padStart(2, "0")}
                  </option>
                ))}
              </select>
            </FormField>
          </div>

          <div className="max-h-56 space-y-1.5 overflow-y-auto rounded-xl border border-slate-200 bg-slate-50 p-3">
            {openInstallments.map((inst, idx) => (
              <div
                key={inst.id}
                className="flex items-center justify-between rounded-lg bg-white px-3 py-1.5 text-xs"
              >
                <span className="font-semibold text-slate-700">
                  {formatSaleInstallmentLabel(
                    {
                      saleNumber: inst.saleNumber ?? sale?.saleNumber,
                      saleId: inst.saleId || sale?.id,
                      installmentNumber: inst.installmentNumber,
                      totalInstallments:
                        inst.totalInstallments ?? sale?.installments.length,
                    },
                    locale
                  )}
                </span>
                <span className="text-slate-600">
                  {formatDate(
                    calculateMonthlyDueDate(recalcFirstDueDate, idx, recalcPaymentDay),
                    locale
                  )}
                </span>
                <span className="tabular-nums font-semibold text-slate-900">
                  {formatCurrency(inst.outstandingBalance)}
                </span>
              </div>
            ))}
          </div>
        </form>
      </Modal>
      <ConfirmDialog
        open={Boolean(deletePaymentTarget)}
        onClose={() => !deletingPayment && setDeletePaymentTarget(null)}
        onConfirm={handleDeleteSalePayment}
        title={t.payments.deletePaymentTitle}
        message={t.payments.deletePaymentMessage}
        confirmLabel={t.payments.deletePayment}
        variant="danger"
        loading={deletingPayment}
      />
    </AppShell>
  );
}

export default function SaleDetailPage() {
  return (
    <Suspense
      fallback={
        <AppShell requiredRole="COMPANY_ACCOUNT">
          <LoadingSkeleton rows={5} />
        </AppShell>
      }
    >
      <SaleDetailContent />
    </Suspense>
  );
}
