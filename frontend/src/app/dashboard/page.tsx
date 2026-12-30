"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowRight,
  BookmarkCheck,
  Boxes,
  CheckCircle2,
  CreditCard,
  DollarSign,
  TrendingUp,
  Wallet,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { EnumBadge } from "@/components/ui/StatusBadge";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { UpcomingPaymentsTable } from "@/components/payments/UpcomingPaymentsTable";
import { dashboardApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  formatCurrency,
  formatDate,
  formatSaleInstallmentLabel,
  getMonthShortName,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  FinancialSummaryResponse,
  InventoryReportResponse,
  MonthlyFinancialReportResponse,
  OverdueInstallmentResponse,
  ReservationSummaryResponse,
} from "@/types/api";

export default function DashboardPage() {
  const { locale, t } = useLocale();
  const toast = useToast();

  const currentYear = new Date().getFullYear();
  const [year, setYear] = useState(currentYear);
  const [threshold, setThreshold] = useState(5);
  const [reportView, setReportView] = useState<"chart" | "table">("chart");
  const [hoveredMonth, setHoveredMonth] = useState<number | null>(null);

  const [summary, setSummary] = useState<FinancialSummaryResponse | null>(null);
  const [monthly, setMonthly] = useState<MonthlyFinancialReportResponse | null>(null);
  const [overdue, setOverdue] = useState<OverdueInstallmentResponse[]>([]);
  const [inventory, setInventory] = useState<InventoryReportResponse | null>(null);
  const [reservationSummary, setReservationSummary] =
    useState<ReservationSummaryResponse | null>(null);
  const requestKey = `${year}:${threshold}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;
  const [payTarget, setPayTarget] = useState<PayableInstallmentTarget | null>(null);
  const [upcomingRefreshKey, setUpcomingRefreshKey] = useState(0);

  const fetchAll = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const [sumRes, monRes, ovRes, invRes, resSum] = await Promise.all([
          dashboardApi.financialSummary(),
          dashboardApi.monthlyReport(year),
          dashboardApi.overdueInstallments(),
          dashboardApi.inventoryReport(threshold),
          reservationsApi.summary().catch(() => null),
        ]);
        if (!isActive()) return;
        setSummary(sumRes);
        setMonthly(monRes);
        setOverdue(ovRes);
        setInventory(invRes);
        setReservationSummary(resSum);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [requestKey, threshold, toast, t.common.unexpectedError, year]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const [sumRes, monRes, ovRes, invRes, resSum] = await Promise.all([
          dashboardApi.financialSummary(),
          dashboardApi.monthlyReport(year),
          dashboardApi.overdueInstallments(),
          dashboardApi.inventoryReport(threshold),
          reservationsApi.summary().catch(() => null),
        ]);
        if (!active) return;
        setSummary(sumRes);
        setMonthly(monRes);
        setOverdue(ovRes);
        setInventory(invRes);
        setReservationSummary(resSum);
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
  }, [requestKey, threshold, toast, t.common.unexpectedError, year]);

  const loadAll = useCallback(async () => {
    setReloading(true);
    setUpcomingRefreshKey((k) => k + 1);
    try {
      await fetchAll();
    } finally {
      setReloading(false);
    }
  }, [fetchAll]);

  const maxMonthlyVal = Math.max(
    1,
    ...(monthly?.months.map((m) =>
      Math.max(Number(m.totalSalesAmount), Number(m.totalReceivedAmount))
    ) || [1])
  );

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.dashboard.title}
        subtitle={t.dashboard.subtitle}
        actions={
          <>
            <Link
              href="/reservations?new=1"
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
            >
              <span>{t.sales.newSale}</span>
            </Link>
            <button
              type="button"
              onClick={() => void loadAll()}
              className="rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.refresh}
            </button>
          </>
        }
      />

      {loading && !summary ? (
        <LoadingSkeleton rows={5} />
      ) : (
        <div className="space-y-6">
          {/* KPI Row */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label={t.dashboard.totalSales}
              value={formatCurrency(summary?.totalSalesAmount)}
              hint={`${summary?.confirmedSalesCount ?? 0} ${t.dashboard.confirmedSales} · ${summary?.draftSalesCount ?? 0} ${t.dashboard.draftSales}`}
              icon={<TrendingUp className="h-5 w-5" />}
              accent="indigo"
            />
            <KpiCard
              label={t.dashboard.totalReceived}
              value={formatCurrency(summary?.totalReceivedPayments)}
              hint={`${summary?.confirmedPaymentsCount ?? 0} ${t.dashboard.confirmedPayments}`}
              icon={<DollarSign className="h-5 w-5" />}
              accent="emerald"
            />
            <KpiCard
              label={t.dashboard.outstandingBalance}
              value={formatCurrency(summary?.totalOutstandingBalance)}
              hint={t.dashboard.receivablesOpen}
              icon={<Wallet className="h-5 w-5" />}
              accent="amber"
            />
            <KpiCard
              label={t.dashboard.overdueAmount}
              value={formatCurrency(summary?.overdueAmount)}
              hint={`${summary?.overdueInstallmentsCount ?? 0} ${t.dashboard.overdueCount}`}
              icon={<AlertTriangle className="h-5 w-5" />}
              accent="rose"
            />
          </div>

          {reservationSummary && (
            <section className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-3">
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600">
                  <BookmarkCheck className="h-5 w-5" />
                </div>
                <div>
                  <h2 className="text-sm font-bold text-slate-900">
                    {t.dashboard.reservationsTitle}
                  </h2>
                  <p className="text-xs text-slate-500">
                    {reservationSummary.activeReservationsCount} {t.dashboard.activeReservations.toLowerCase()} ·{" "}
                    {t.reservations.summaryReceived}: {formatCurrency(reservationSummary.totalReceivedAmount)} ·{" "}
                    {t.dashboard.openReservationBalance}: {formatCurrency(reservationSummary.totalOutstandingAmount)}
                  </p>
                </div>
              </div>
              <Link
                href="/reservations"
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
              >
                <span>{t.dashboard.viewReservations}</span>
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </section>
          )}

          {/* Upcoming Payments Table */}
          <section id="upcoming-payments">
            <UpcomingPaymentsTable
              refreshTrigger={upcomingRefreshKey}
              onPaymentRegistered={() => fetchAll()}
            />
          </section>

          {/* Monthly Financial Report */}
          <section
            id="monthly-report"
            className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:p-6"
          >
            <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h2 className="text-base font-bold text-slate-900 sm:text-lg">
                  {t.dashboard.monthlyReportTitle}
                </h2>
                <p className="text-xs text-slate-500 sm:text-sm">
                  {t.dashboard.monthlyReportSubtitle}
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <div className="inline-flex rounded-xl border border-slate-200 bg-slate-100 p-0.5 text-xs font-semibold">
                  <button
                    type="button"
                    onClick={() => setReportView("chart")}
                    className={`rounded-lg px-2.5 py-1 transition ${
                      reportView === "chart"
                        ? "bg-white text-indigo-700 shadow-xs"
                        : "text-slate-600"
                    }`}
                  >
                    {t.dashboard.chartMode}
                  </button>
                  <button
                    type="button"
                    onClick={() => setReportView("table")}
                    className={`rounded-lg px-2.5 py-1 transition ${
                      reportView === "table"
                        ? "bg-white text-indigo-700 shadow-xs"
                        : "text-slate-600"
                    }`}
                  >
                    {t.dashboard.tableMode}
                  </button>
                </div>

                <select
                  value={year}
                  onChange={(e) => setYear(Number(e.target.value))}
                  aria-label="Year"
                  className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 focus:border-indigo-500 focus:outline-none"
                >
                  {[currentYear - 2, currentYear - 1, currentYear, currentYear + 1].map(
                    (y) => (
                      <option key={y} value={y}>
                        {y}
                      </option>
                    )
                  )}
                </select>
              </div>
            </div>

            {monthly && (
              <div className="mb-5 grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div className="flex items-center justify-between rounded-xl bg-indigo-50/70 px-4 py-3">
                  <span className="text-xs font-semibold uppercase tracking-wide text-indigo-700">
                    {t.dashboard.annualSales} ({monthly.year})
                  </span>
                  <span className="tabular-nums text-base font-bold text-indigo-900">
                    {formatCurrency(monthly.annualSalesAmount)}
                  </span>
                </div>
                <div className="flex items-center justify-between rounded-xl bg-emerald-50/70 px-4 py-3">
                  <span className="text-xs font-semibold uppercase tracking-wide text-emerald-700">
                    {t.dashboard.annualReceived} ({monthly.year})
                  </span>
                  <span className="tabular-nums text-base font-bold text-emerald-900">
                    {formatCurrency(monthly.annualReceivedAmount)}
                  </span>
                </div>
              </div>
            )}

            {reportView === "chart" ? (
              <div className="space-y-3">
                <div className="flex items-center gap-4 text-xs font-medium text-slate-600">
                  <span className="inline-flex items-center gap-1.5">
                    <span className="h-2.5 w-2.5 rounded-xs bg-indigo-500" />
                    {t.dashboard.totalSales}
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <span className="h-2.5 w-2.5 rounded-xs bg-emerald-500" />
                    {t.dashboard.totalReceived}
                  </span>
                </div>

                <div className="overflow-x-auto pb-2">
                  <div className="grid min-w-[600px] grid-cols-12 items-end gap-2 rounded-xl border border-slate-100 bg-slate-50/50 px-3 pb-3 pt-8">
                    {(monthly?.months || []).map((m) => {
                      const salesH = Math.max(
                        4,
                        Math.round((Number(m.totalSalesAmount) / maxMonthlyVal) * 140)
                      );
                      const recH = Math.max(
                        4,
                        Math.round((Number(m.totalReceivedAmount) / maxMonthlyVal) * 140)
                      );
                      const isHovered = hoveredMonth === m.month;

                      return (
                        <div
                          key={m.month}
                          onMouseEnter={() => setHoveredMonth(m.month)}
                          onMouseLeave={() => setHoveredMonth(null)}
                          className="relative flex flex-col items-center gap-1.5"
                        >
                          {isHovered && (
                            <div className="pointer-events-none absolute -top-14 left-1/2 z-20 w-40 -translate-x-1/2 rounded-lg bg-slate-900 px-2.5 py-1.5 text-[11px] text-white shadow-lg">
                              <p className="font-semibold">
                                {getMonthShortName(m.month, locale)} {m.year}
                              </p>
                              <p className="tabular-nums text-indigo-300">
                                {t.dashboard.totalSales}: {formatCurrency(m.totalSalesAmount)}
                              </p>
                              <p className="tabular-nums text-emerald-300">
                                {t.dashboard.totalReceived}:{" "}
                                {formatCurrency(m.totalReceivedAmount)}
                              </p>
                            </div>
                          )}
                          <div className="flex h-[145px] items-end gap-1">
                            <div
                              style={{ height: `${salesH}px` }}
                              className="w-3 rounded-t-md bg-indigo-500 transition-all hover:bg-indigo-600 sm:w-3.5"
                            />
                            <div
                              style={{ height: `${recH}px` }}
                              className="w-3 rounded-t-md bg-emerald-500 transition-all hover:bg-emerald-600 sm:w-3.5"
                            />
                          </div>
                          <span className="text-[11px] font-medium text-slate-500">
                            {getMonthShortName(m.month, locale)}
                          </span>
                        </div>
                      );
                    })}
                  </div>
                </div>
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                      <th className="py-2.5 pr-3">{t.dashboard.month}</th>
                      <th className="px-3 py-2.5 text-right">{t.dashboard.salesCount}</th>
                      <th className="px-3 py-2.5 text-right">{t.dashboard.totalSales}</th>
                      <th className="px-3 py-2.5 text-right">{t.dashboard.receivedCount}</th>
                      <th className="px-3 py-2.5 text-right">{t.dashboard.totalReceived}</th>
                      <th className="px-3 py-2.5 text-right">{t.dashboard.scheduledAmount}</th>
                      <th className="py-2.5 pl-3 text-right">{t.dashboard.outstandingAmount}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {(monthly?.months || []).map((m) => (
                      <tr key={m.month} className="hover:bg-slate-50/70">
                        <td className="py-2.5 pr-3 font-medium text-slate-800">
                          {getMonthShortName(m.month, locale)} {m.year}
                        </td>
                        <td className="tabular-nums px-3 py-2.5 text-right text-slate-600">
                          {m.salesCount}
                        </td>
                        <td className="tabular-nums px-3 py-2.5 text-right font-medium text-slate-900">
                          {formatCurrency(m.totalSalesAmount)}
                        </td>
                        <td className="tabular-nums px-3 py-2.5 text-right text-slate-600">
                          {m.receivedPaymentsCount}
                        </td>
                        <td className="tabular-nums px-3 py-2.5 text-right font-medium text-emerald-700">
                          {formatCurrency(m.totalReceivedAmount)}
                        </td>
                        <td className="tabular-nums px-3 py-2.5 text-right text-slate-600">
                          {formatCurrency(m.scheduledInstallmentsAmount)}
                        </td>
                        <td className="tabular-nums py-2.5 pl-3 text-right font-medium text-amber-700">
                          {formatCurrency(m.outstandingInstallmentsAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Bottom Split: Overdue Watchlist & Inventory Health */}
          <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
            {/* Overdue Installments */}
            <section
              id="overdue"
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs xl:col-span-7 sm:p-6"
            >
              <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-base font-bold text-slate-900 sm:text-lg">
                    {t.dashboard.overdueWatchTitle}
                  </h2>
                  <p className="text-xs text-slate-500">{t.dashboard.overdueWatchSubtitle}</p>
                </div>
                <Link
                  href="/installments?overdueOnly=true"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                >
                  <span>{t.dashboard.viewAllInstallments}</span>
                  <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>

              {overdue.length === 0 ? (
                <div className="flex items-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50/70 px-4 py-4 text-sm font-medium text-emerald-800">
                  <CheckCircle2 className="h-5 w-5 shrink-0 text-emerald-600" />
                  <span>{t.dashboard.noOverdue}</span>
                </div>
              ) : (
                <div className="space-y-2.5">
                  {overdue.slice(0, 8).map((item) => (
                    <div
                      key={item.installmentId}
                      className="flex flex-col justify-between gap-3 rounded-xl border border-slate-200/80 p-3.5 transition hover:border-slate-300 sm:flex-row sm:items-center"
                    >
                      <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <Link
                            href={`/customers/detail?id=${item.customerId}`}
                            className="truncate text-sm font-semibold text-slate-900 hover:text-indigo-600"
                          >
                            {item.customerName}
                          </Link>
                          <EnumBadge category="installmentStatus" value={item.status} />
                          <span className="rounded-md bg-rose-50 px-2 py-0.5 text-[11px] font-semibold text-rose-700">
                            {item.daysOverdue} {t.dashboard.daysOverdue}
                          </span>
                        </div>
                        <p className="text-xs text-slate-500">
                          {formatSaleInstallmentLabel(
                            {
                              saleNumber: item.saleNumber,
                              saleId: item.saleId,
                              installmentNumber: item.installmentNumber,
                              totalInstallments: item.totalInstallments,
                            },
                            locale
                          )}{" "}
                          · {t.dashboard.dueDate}: {formatDate(item.dueDate, locale)}
                        </p>
                      </div>

                      <div className="flex items-center justify-between gap-3 sm:justify-end">
                        <div className="text-left sm:text-right">
                          <p className="tabular-nums text-sm font-bold text-slate-900">
                            {formatCurrency(item.outstandingBalance)}
                          </p>
                          <p className="tabular-nums text-[11px] text-slate-400">
                            {t.common.of} {formatCurrency(item.amount)}
                          </p>
                        </div>

                        <div className="flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() =>
                              setPayTarget({
                                saleId: item.saleId,
                                installmentId: item.installmentId,
                                installmentNumber: item.installmentNumber,
                                installmentLabel: formatSaleInstallmentLabel(
                                  {
                                    saleNumber: item.saleNumber,
                                    saleId: item.saleId,
                                    installmentNumber: item.installmentNumber,
                                    totalInstallments: item.totalInstallments,
                                  },
                                  locale
                                ),
                                outstandingBalance: item.outstandingBalance,
                                customerName: item.customerName,
                              })
                            }
                            className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                          >
                            <CreditCard className="h-3.5 w-3.5" />
                            <span>{t.dashboard.payNow}</span>
                          </button>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>

            {/* Inventory Health */}
            <section
              id="inventory-health"
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs xl:col-span-5 sm:p-6"
            >
              <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-base font-bold text-slate-900 sm:text-lg">
                    {t.dashboard.inventoryHealthTitle}
                  </h2>
                  <p className="text-xs text-slate-500">
                    {t.dashboard.inventoryHealthSubtitle}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <label className="text-xs text-slate-500">{t.dashboard.threshold}:</label>
                  <select
                    value={threshold}
                    onChange={(e) => setThreshold(Number(e.target.value))}
                    className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs font-semibold text-slate-700"
                  >
                    {[5, 10, 20].map((v) => (
                      <option key={v} value={v}>
                        {v}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              {inventory && (
                <div className="space-y-4">
                  <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
                    <div className="rounded-xl bg-slate-50 p-3">
                      <p className="text-[11px] font-medium text-slate-500">
                        {t.dashboard.totalProducts}
                      </p>
                      <p className="tabular-nums mt-1 text-lg font-bold text-slate-900">
                        {inventory.totalProducts}
                      </p>
                    </div>
                    <div className="rounded-xl bg-slate-50 p-3">
                      <p className="text-[11px] font-medium text-slate-500">
                        {t.dashboard.totalUnits}
                      </p>
                      <p className="tabular-nums mt-1 text-lg font-bold text-slate-900">
                        {inventory.totalUnitsInStock}
                      </p>
                    </div>
                    <div className="col-span-2 rounded-xl bg-indigo-50/70 p-3 sm:col-span-1">
                      <p className="text-[11px] font-medium text-indigo-700">
                        {t.dashboard.inventoryValue}
                      </p>
                      <p className="tabular-nums mt-1 truncate text-base font-bold text-indigo-900">
                        {formatCurrency(inventory.totalInventoryValue)}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-3">
                    <div className="flex flex-1 items-center justify-between rounded-xl border border-rose-200 bg-rose-50/60 px-3 py-2 text-xs font-semibold text-rose-800">
                      <span>{t.dashboard.outOfStock}</span>
                      <span className="tabular-nums text-sm">{inventory.outOfStockCount}</span>
                    </div>
                    <div className="flex flex-1 items-center justify-between rounded-xl border border-amber-200 bg-amber-50/60 px-3 py-2 text-xs font-semibold text-amber-800">
                      <span>{t.dashboard.lowStock}</span>
                      <span className="tabular-nums text-sm">{inventory.lowStockCount}</span>
                    </div>
                  </div>

                  <div className="space-y-2">
                    {inventory.products.slice(0, 5).map((p) => (
                      <div
                        key={p.productId}
                        className="flex items-center justify-between rounded-xl border border-slate-100 px-3 py-2 text-xs"
                      >
                        <div className="flex min-w-0 items-center gap-2">
                          <Boxes className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                          <span className="truncate font-medium text-slate-800">{p.name}</span>
                        </div>
                        <div className="flex shrink-0 items-center gap-2">
                          <span className="tabular-nums font-semibold text-slate-700">
                            {p.quantity}
                          </span>
                          <span
                            className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                              p.quantity === 0
                                ? "bg-rose-100 text-rose-700"
                                : p.quantity <= threshold
                                ? "bg-amber-100 text-amber-800"
                                : "bg-emerald-100 text-emerald-700"
                            }`}
                          >
                            {p.stockStatus}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>

                  <Link
                    href="/inventory?tab=report"
                    className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                  >
                    <span>{t.dashboard.viewAllInventory}</span>
                    <ArrowRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              )}
            </section>
          </div>
        </div>
      )}

      <RegisterPaymentModal
        target={payTarget}
        onClose={() => setPayTarget(null)}
        onSuccess={loadAll}
      />
    </AppShell>
  );
}
