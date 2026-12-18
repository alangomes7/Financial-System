"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  BellRing,
  Check,
  CreditCard,
  Download,
  Printer,
  XCircle,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { customersApi, salesApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName, saveDownloadedFile } from "@/lib/file-saver";
import { formatCpf, formatCurrency, formatDate, formatDateTime } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CustomerResponse, SaleResponse } from "@/types/api";

function SaleDetailContent() {
  const searchParams = useSearchParams();
  const saleId = searchParams.get("id") || "";
  const { locale, t } = useLocale();
  const toast = useToast();

  const [sale, setSale] = useState<SaleResponse | null>(null);
  const [customer, setCustomer] = useState<CustomerResponse | null>(null);
  const [loading, setLoading] = useState(true);

  const [confirmOpen, setConfirmOpen] = useState(false);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [actionLoading, setActionLoading] = useState(false);
  const [downloadingPdf, setDownloadingPdf] = useState(false);
  const [payTarget, setPayTarget] = useState<PayableInstallmentTarget | null>(null);

  const loadSale = useCallback(async () => {
    if (!saleId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    try {
      const s = await salesApi.get(saleId);
      setSale(s);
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

  const handleCancel = async () => {
    if (!sale) return;
    setActionLoading(true);
    try {
      await salesApi.cancel(sale.id);
      toast.success(t.sales.cancelledToast);
      setCancelOpen(false);
      await loadSale();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActionLoading(false);
    }
  };

  const handleDownloadPdf = async () => {
    if (!sale) return;
    setDownloadingPdf(true);
    try {
      const result = await saveDownloadedFile({
        title: t.sales.downloadPdf,
        defaultFileName: buildDatedFileName(`resumo-venda-${sale.id.slice(0, 8)}`, "pdf"),
        mimeType: "application/pdf",
        fetchFile: () => salesApi.downloadSalePdf(sale.id),
      });
      if (result.status === "saved") {
        toast.success(t.sales.pdfDownloadedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDownloadingPdf(false);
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
            title={`${t.sales.saleDetailTitle}`}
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
                <button
                  type="button"
                  onClick={() => void handleDownloadPdf()}
                  disabled={downloadingPdf}
                  className="no-print inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-2 text-sm font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
                >
                  <Download className="h-4 w-4" />
                  <span>{downloadingPdf ? t.sales.exportingPdf : t.sales.downloadPdf}</span>
                </button>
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
                  <button
                    type="button"
                    onClick={() => setCancelOpen(true)}
                    className="no-print inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100"
                  >
                    <XCircle className="h-4 w-4" />
                    <span>{t.sales.cancelSale}</span>
                  </button>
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
            <h2 className="mb-4 text-base font-bold text-slate-900">
              {t.sales.installmentsTitle} ({sale.installments.length})
            </h2>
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
                        #{inst.installmentNumber}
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
                          {sale.status !== "CANCELLED" &&
                            Number(inst.outstandingBalance) > 0 && (
                              <>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setPayTarget({
                                      installmentId: inst.id,
                                      installmentNumber: inst.installmentNumber,
                                      outstandingBalance: inst.outstandingBalance,
                                      customerName: customer?.name,
                                    })
                                  }
                                  className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                                >
                                  <CreditCard className="h-3.5 w-3.5" />
                                  <span>{t.sales.registerPayment}</span>
                                </button>
                                <Link
                                  href={`/reminders?action=new&customerId=${sale.customerId}&installmentId=${inst.id}`}
                                  className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                                >
                                  <BellRing className="h-3.5 w-3.5" />
                                  <span>{t.installments.sendReminder}</span>
                                </Link>
                              </>
                            )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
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

      <ConfirmDialog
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
