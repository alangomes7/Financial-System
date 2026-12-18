"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Check, Download, Eye, FileDown, Plus, ShoppingCart, XCircle } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { customersApi, salesApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName, saveDownloadedFile } from "@/lib/file-saver";
import { formatCurrency, formatDate } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CustomerResponse, SaleResponse, SaleStatus } from "@/types/api";

const STATUS_OPTIONS: Array<SaleStatus | ""> = ["", "DRAFT", "CONFIRMED", "CANCELLED"];

function SalesContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as SaleStatus | null) || "";
  const customerParam = searchParams.get("customerId") || "";

  const [sales, setSales] = useState<SaleResponse[]>([]);
  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [loading, setLoading] = useState(true);

  const [confirmTarget, setConfirmTarget] = useState<SaleResponse | null>(null);
  const [cancelTarget, setCancelTarget] = useState<SaleResponse | null>(null);
  const [actionLoading, setActionLoading] = useState(false);
  const [exportingSummaryPdf, setExportingSummaryPdf] = useState(false);
  const [downloadingSaleId, setDownloadingSaleId] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [salesRes, custRes] = await Promise.all([
        salesApi.list({
          customerId: customerParam || undefined,
          status: statusParam || undefined,
        }),
        customersApi.list(),
      ]);
      setSales(salesRes);
      setCustomers(custRes);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [customerParam, statusParam, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const customerMap = useMemo(() => {
    const map = new Map<string, CustomerResponse>();
    for (const c of customers) map.set(c.id, c);
    return map;
  }, [customers]);

  const updateFilter = (nextStatus: string, nextCustomerId: string) => {
    const qs = new URLSearchParams();
    if (nextStatus) qs.set("status", nextStatus);
    if (nextCustomerId) qs.set("customerId", nextCustomerId);
    const str = qs.toString();
    router.replace(str ? `/sales?${str}` : "/sales");
  };

  const handleConfirmSale = async () => {
    if (!confirmTarget) return;
    setActionLoading(true);
    try {
      await salesApi.confirm(confirmTarget.id);
      toast.success(t.sales.confirmedToast);
      setConfirmTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActionLoading(false);
    }
  };

  const handleCancelSale = async () => {
    if (!cancelTarget) return;
    setActionLoading(true);
    try {
      await salesApi.cancel(cancelTarget.id);
      toast.success(t.sales.cancelledToast);
      setCancelTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActionLoading(false);
    }
  };

  const handleExportSummaryPdf = async () => {
    setExportingSummaryPdf(true);
    try {
      const selectedCustomer = customerParam ? customerMap.get(customerParam) : undefined;
      const prefix = selectedCustomer
        ? `resumo-vendas-${selectedCustomer.name.toLowerCase().replace(/\s+/g, "-")}`
        : "resumo-vendas";
      const result = await saveDownloadedFile({
        title: t.sales.exportSummaryPdf,
        defaultFileName: buildDatedFileName(prefix, "pdf"),
        mimeType: "application/pdf",
        fetchFile: () =>
          salesApi.downloadSummaryPdf({
            customerId: customerParam || undefined,
            status: statusParam || undefined,
          }),
      });
      if (result.status === "saved") {
        toast.success(t.sales.pdfDownloadedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setExportingSummaryPdf(false);
    }
  };

  const handleDownloadSalePdf = async (saleId: string) => {
    setDownloadingSaleId(saleId);
    try {
      const result = await saveDownloadedFile({
        title: t.sales.downloadPdf,
        defaultFileName: buildDatedFileName(`resumo-venda-${saleId.slice(0, 8)}`, "pdf"),
        mimeType: "application/pdf",
        fetchFile: () => salesApi.downloadSalePdf(saleId),
      });
      if (result.status === "saved") {
        toast.success(t.sales.pdfDownloadedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDownloadingSaleId(null);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.sales.title}
        subtitle={t.sales.subtitle}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => void handleExportSummaryPdf()}
              disabled={exportingSummaryPdf}
              className="inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 shadow-xs transition hover:bg-slate-50 disabled:opacity-50"
            >
              <FileDown className="h-4 w-4" />
              <span>
                {exportingSummaryPdf ? t.sales.exportingPdf : t.sales.exportSummaryPdf}
              </span>
            </button>
            <Link
              href="/sales/new"
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.sales.newSale}</span>
            </Link>
          </div>
        }
      />

      {/* Filter Bar */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
          {STATUS_OPTIONS.map((st) => (
            <button
              key={st || "ALL"}
              type="button"
              onClick={() => updateFilter(st, customerParam)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition sm:text-sm ${
                statusParam === st
                  ? "bg-indigo-50 text-indigo-700"
                  : "text-slate-600 hover:text-slate-900"
              }`}
            >
              {st ? t.enums.saleStatus[st] : t.common.all}
            </button>
          ))}
        </div>

        <select
          value={customerParam}
          onChange={(e) => updateFilter(statusParam, e.target.value)}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">{t.sales.customer}: {t.common.all}</option>
          {customers.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : sales.length === 0 ? (
        <EmptyState
          title={t.common.noData}
          icon={<ShoppingCart className="h-6 w-6" />}
          action={
            <Link
              href="/sales/new"
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.sales.newSale}</span>
            </Link>
          }
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.sales.customer}</th>
                    <th className="px-4 py-3.5">{t.sales.saleDate}</th>
                    <th className="px-4 py-3.5">{t.sales.saleStatus}</th>
                    <th className="px-4 py-3.5">{t.sales.financialStatus}</th>
                    <th className="px-4 py-3.5 text-right">{t.sales.totalAmount}</th>
                    <th className="px-4 py-3.5 text-right">{t.sales.outstanding}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {sales.map((sale) => (
                    <tr key={sale.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-3">
                          {(() => {
                            const cust = customerMap.get(sale.customerId);
                            const custName = cust?.name || sale.customerId.slice(0, 8);
                            return (
                              <CustomerAvatar
                                customerId={sale.customerId}
                                name={custName}
                                photo={cust?.photo}
                                updatedAt={cust?.updatedAt}
                                size="sm"
                              />
                            );
                          })()}
                          <div>
                            <Link
                              href={`/sales/detail?id=${sale.id}`}
                              className="font-semibold text-slate-900 hover:text-indigo-600"
                            >
                              {customerMap.get(sale.customerId)?.name ||
                                sale.customerId.slice(0, 8)}
                            </Link>
                            <p className="text-xs text-slate-400">
                              {sale.items.length} {t.sales.itemsCount} · {sale.installments.length}{" "}
                              {t.installments.title}
                            </p>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-3.5 text-slate-600">
                        {formatDate(sale.saleDate, locale)}
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="saleStatus" value={sale.status} />
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge
                          category="saleFinancialStatus"
                          value={sale.financialStatus}
                        />
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-semibold text-slate-900">
                        {formatCurrency(sale.totalAmount)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-medium text-amber-700">
                        {formatCurrency(sale.outstandingBalance)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          {sale.status === "DRAFT" && (
                            <button
                              type="button"
                              onClick={() => setConfirmTarget(sale)}
                              title={t.sales.confirmSale}
                              className="inline-flex items-center gap-1 rounded-lg bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                            >
                              <Check className="h-3.5 w-3.5" />
                              <span>{t.common.confirm}</span>
                            </button>
                          )}
                          {sale.status !== "CANCELLED" && (
                            <button
                              type="button"
                              onClick={() => setCancelTarget(sale)}
                              title={t.sales.cancelSale}
                              className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                            >
                              <XCircle className="h-4 w-4" />
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => void handleDownloadSalePdf(sale.id)}
                            disabled={downloadingSaleId === sale.id}
                            title={t.sales.downloadPdf}
                            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-indigo-600 disabled:opacity-40"
                          >
                            <Download className="h-4 w-4" />
                          </button>
                          <Link
                            href={`/sales/detail?id=${sale.id}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            <span>{t.common.details}</span>
                          </Link>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {sales.map((sale) => (
              <div
                key={sale.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <Link
                      href={`/sales/detail?id=${sale.id}`}
                      className="text-base font-semibold text-slate-900"
                    >
                      {customerMap.get(sale.customerId)?.name || sale.customerId.slice(0, 8)}
                    </Link>
                    <p className="text-xs text-slate-500">{formatDate(sale.saleDate, locale)}</p>
                  </div>
                  <div className="flex flex-col items-end gap-1">
                    <EnumBadge category="saleStatus" value={sale.status} />
                    <EnumBadge category="saleFinancialStatus" value={sale.financialStatus} />
                  </div>
                </div>
                <div className="mt-3 flex items-center justify-between text-xs">
                  <span className="tabular-nums font-bold text-slate-900">
                    {formatCurrency(sale.totalAmount)}
                  </span>
                  <span className="tabular-nums text-amber-700">
                    {t.sales.outstanding}: {formatCurrency(sale.outstandingBalance)}
                  </span>
                </div>
                <div className="mt-3 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => void handleDownloadSalePdf(sale.id)}
                    disabled={downloadingSaleId === sale.id}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 disabled:opacity-50"
                  >
                    <Download className="h-3.5 w-3.5" />
                    <span>PDF</span>
                  </button>
                  {sale.status === "DRAFT" && (
                    <button
                      type="button"
                      onClick={() => setConfirmTarget(sale)}
                      className="rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white"
                    >
                      {t.sales.confirmSale}
                    </button>
                  )}
                  <Link
                    href={`/sales/detail?id=${sale.id}`}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700"
                  >
                    {t.common.details}
                  </Link>
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      <ConfirmDialog
        open={Boolean(confirmTarget)}
        onClose={() => setConfirmTarget(null)}
        onConfirm={handleConfirmSale}
        title={t.sales.confirmSaleTitle}
        message={t.sales.confirmSaleMessage}
        confirmLabel={t.sales.confirmSale}
        variant="primary"
        loading={actionLoading}
      />

      <ConfirmDialog
        open={Boolean(cancelTarget)}
        onClose={() => setCancelTarget(null)}
        onConfirm={handleCancelSale}
        title={t.sales.cancelSaleTitle}
        message={t.sales.cancelSaleMessage}
        confirmLabel={t.sales.cancelSale}
        loading={actionLoading}
      />
    </AppShell>
  );
}

export default function SalesPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <SalesContent />
    </Suspense>
  );
}
