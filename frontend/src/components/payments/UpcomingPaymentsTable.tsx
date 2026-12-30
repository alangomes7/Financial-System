"use client";

import React, { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  CalendarClock,
  CheckCircle2,
  CreditCard,
  ExternalLink,
  RefreshCw,
  Search,
  X,
} from "lucide-react";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { CustomerWhatsAppButton } from "@/components/whatsapp/CustomerWhatsAppButton";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { customersApi, installmentsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency, formatDate } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import {
  buildPayableTargetFromUpcomingItem,
  buildUpcomingPaymentsQueryParams,
  formatInstallmentProgress,
  formatUpcomingSaleReference,
  getUpcomingPaymentViewState,
  hasActiveUpcomingPaymentFilters,
  isOverdueRowHighlighted,
  type UpcomingPaymentSortDir,
} from "@/lib/upcoming-payments";
import type {
  CustomerResponse,
  UpcomingPaymentItemResponse,
  UpcomingPaymentStatus,
  UpcomingPaymentsPageResponse,
} from "@/types/api";

interface UpcomingPaymentsTableProps {
  title?: string;
  subtitle?: string;
  fixedCustomerId?: string;
  defaultPageSize?: number;
  refreshTrigger?: number;
  onPaymentRegistered?: () => void | Promise<void>;
  headerActions?: React.ReactNode;
}

const STATUS_FILTER_OPTIONS: Array<UpcomingPaymentStatus | ""> = [
  "",
  "OVERDUE",
  "DUE_TODAY",
  "UPCOMING",
  "PARTIALLY_PAID",
];

export function UpcomingPaymentsTable({
  title,
  subtitle,
  fixedCustomerId,
  defaultPageSize = 10,
  refreshTrigger = 0,
  onPaymentRegistered,
  headerActions,
}: UpcomingPaymentsTableProps) {
  const { locale, t } = useLocale();

  const [customerId, setCustomerId] = useState(fixedCustomerId ?? "");
  const [status, setStatus] = useState<UpcomingPaymentStatus | "">("");
  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [sortDir, setSortDir] = useState<UpcomingPaymentSortDir>("asc");
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(defaultPageSize);
  const [localRefreshNonce, setLocalRefreshNonce] = useState(0);

  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [data, setData] = useState<UpcomingPaymentsPageResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const [payTarget, setPayTarget] = useState<PayableInstallmentTarget | null>(null);

  const effectiveCustomerId = fixedCustomerId ?? customerId;

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 250);
    return () => clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    if (fixedCustomerId) return;
    let active = true;
    customersApi
      .list(undefined, true)
      .then((res) => {
        if (!active) return;
        setCustomers(
          [...res].sort((a, b) => a.name.localeCompare(b.name, "pt-BR"))
        );
      })
      .catch(() => {
        // Customer filter dropdown falls back silently if list fetch fails.
      });
    return () => {
      active = false;
    };
  }, [fixedCustomerId]);

  const queryParams = useMemo(
    () =>
      buildUpcomingPaymentsQueryParams({
        customerId: effectiveCustomerId,
        status,
        search: debouncedSearch,
        sortDir,
        page,
        size,
      }),
    [debouncedSearch, effectiveCustomerId, page, size, sortDir, status]
  );

  const requestKey = `${JSON.stringify(queryParams)}:${refreshTrigger}:${localRefreshNonce}`;
  const loading = reloading || loadedKey !== requestKey;

  const fetchUpcoming = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const res = await installmentsApi.upcoming(queryParams);
        if (!isActive()) return;
        setData(res);
        setError(null);
      } catch (err) {
        if (!isActive()) return;
        setError(err instanceof ApiError ? err.message : t.upcomingPayments.loadError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [queryParams, requestKey, t.upcomingPayments.loadError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const res = await installmentsApi.upcoming(queryParams);
        if (!active) return;
        setData(res);
        setError(null);
      } catch (err) {
        if (!active) return;
        setError(err instanceof ApiError ? err.message : t.upcomingPayments.loadError);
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
  }, [queryParams, requestKey, t.upcomingPayments.loadError]);

  const reload = useCallback(async () => {
    setReloading(true);
    try {
      await fetchUpcoming();
    } finally {
      setReloading(false);
    }
  }, [fetchUpcoming]);

  const handlePaymentSuccess = useCallback(async () => {
    setLocalRefreshNonce((n) => n + 1);
    await onPaymentRegistered?.();
  }, [onPaymentRegistered]);

  const handleClearFilters = () => {
    if (!fixedCustomerId) setCustomerId("");
    setStatus("");
    setSearchInput("");
    setDebouncedSearch("");
    setSortDir("asc");
    setPage(0);
  };

  const toggleSortDir = () => {
    setSortDir((prev) => (prev === "asc" ? "desc" : "asc"));
    setPage(0);
  };

  const filtersActive = hasActiveUpcomingPaymentFilters(
    {
      customerId: effectiveCustomerId,
      status,
      search: debouncedSearch,
      sortDir,
      page,
      size,
    },
    fixedCustomerId
  );

  const items = data?.items ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;
  const viewState = getUpcomingPaymentViewState({
    loading,
    error,
    itemCount: items.length,
  });

  const rangeStart = totalElements === 0 ? 0 : page * size + 1;
  const rangeEnd = totalElements === 0 ? 0 : Math.min(totalElements, page * size + items.length);

  const openPayModal = (item: UpcomingPaymentItemResponse) => {
    setPayTarget(buildPayableTargetFromUpcomingItem(item, locale));
  };

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:p-6">
      {/* Header & Summary Chips */}
      <div className="mb-5 flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
        <div>
          <h2 className="text-base font-bold text-slate-900 sm:text-lg">
            {title ?? t.upcomingPayments.title}
          </h2>
          <p className="text-xs text-slate-500 sm:text-sm">
            {subtitle ?? t.upcomingPayments.subtitle}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {data && (
            <div className="flex flex-wrap items-center gap-1.5 text-xs">
              <span className="rounded-full bg-slate-100 px-2.5 py-1 font-semibold text-slate-700">
                {t.upcomingPayments.summaryOpenTotal}:{" "}
                <span className="tabular-nums text-slate-900">
                  {formatCurrency(data.totalOutstandingAmount)}
                </span>
              </span>
              {data.overdueCount > 0 && (
                <span className="rounded-full bg-rose-50 px-2.5 py-1 font-semibold text-rose-700 ring-1 ring-inset ring-rose-200">
                  {data.overdueCount} {t.enums.upcomingPaymentStatus.OVERDUE}
                </span>
              )}
              {data.dueTodayCount > 0 && (
                <span className="rounded-full bg-amber-50 px-2.5 py-1 font-semibold text-amber-800 ring-1 ring-inset ring-amber-200">
                  {data.dueTodayCount} {t.enums.upcomingPaymentStatus.DUE_TODAY}
                </span>
              )}
              {data.upcomingCount > 0 && (
                <span className="rounded-full bg-slate-50 px-2.5 py-1 font-semibold text-slate-700 ring-1 ring-inset ring-slate-200">
                  {data.upcomingCount} {t.enums.upcomingPaymentStatus.UPCOMING}
                </span>
              )}
              {data.partiallyPaidCount > 0 && (
                <span className="rounded-full bg-indigo-50 px-2.5 py-1 font-semibold text-indigo-700 ring-1 ring-inset ring-indigo-200">
                  {data.partiallyPaidCount} {t.enums.upcomingPaymentStatus.PARTIALLY_PAID}
                </span>
              )}
            </div>
          )}
          {headerActions}
        </div>
      </div>

      {/* Filters Toolbar */}
      <div className="mb-4 space-y-3">
        <div className="flex flex-col gap-2.5 md:flex-row md:items-center">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder={t.upcomingPayments.searchPlaceholder}
              aria-label={t.upcomingPayments.searchPlaceholder}
              className="w-full rounded-xl border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm text-slate-800 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>

          {!fixedCustomerId && (
            <select
              value={customerId}
              onChange={(e) => {
                setCustomerId(e.target.value);
                setPage(0);
              }}
              aria-label={t.upcomingPayments.filterCustomer}
              className="w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm text-slate-700 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 md:w-56"
            >
              <option value="">{t.upcomingPayments.allCustomers}</option>
              {customers.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          )}

          <button
            type="button"
            onClick={toggleSortDir}
            title={t.upcomingPayments.sortByDueDate}
            className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            {sortDir === "asc" ? (
              <ArrowUp className="h-3.5 w-3.5 text-indigo-600" />
            ) : (
              <ArrowDown className="h-3.5 w-3.5 text-indigo-600" />
            )}
            <span>
              {sortDir === "asc"
                ? t.upcomingPayments.sortDueDateAsc
                : t.upcomingPayments.sortDueDateDesc}
            </span>
          </button>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2">
          <div
            role="group"
            aria-label={t.upcomingPayments.filterStatus}
            className="flex flex-wrap items-center gap-1 rounded-xl border border-slate-200 bg-slate-50/70 p-1"
          >
            {STATUS_FILTER_OPTIONS.map((opt) => (
              <button
                key={opt || "ALL"}
                type="button"
                onClick={() => {
                  setStatus(opt);
                  setPage(0);
                }}
                aria-pressed={status === opt}
                className={`rounded-lg px-2.5 py-1 text-xs font-semibold transition ${
                  status === opt
                    ? "bg-white text-indigo-700 shadow-xs"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                {opt
                  ? t.enums.upcomingPaymentStatus[opt]
                  : t.upcomingPayments.allStatuses}
              </button>
            ))}
          </div>

          {filtersActive && (
            <button
              type="button"
              onClick={handleClearFilters}
              className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-semibold text-slate-600 hover:bg-slate-100 hover:text-slate-900"
            >
              <X className="h-3.5 w-3.5" />
              <span>{t.upcomingPayments.clearFilters}</span>
            </button>
          )}
        </div>
      </div>

      {/* Content Area */}
      {viewState === "loading" ? (
        <LoadingSkeleton rows={4} />
      ) : viewState === "error" ? (
        <div
          role="alert"
          className="flex flex-col items-center justify-center gap-3 rounded-xl border border-rose-200 bg-rose-50/70 px-4 py-8 text-center"
        >
          <AlertCircle className="h-6 w-6 text-rose-600" />
          <p className="text-sm font-medium text-rose-800">{error}</p>
          <button
            type="button"
            onClick={() => void reload()}
            className="inline-flex items-center gap-1.5 rounded-xl bg-white px-3.5 py-2 text-xs font-semibold text-rose-700 ring-1 ring-inset ring-rose-200 hover:bg-rose-50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.upcomingPayments.retry}</span>
          </button>
        </div>
      ) : viewState === "empty" ? (
        <EmptyState
          title={
            filtersActive
              ? t.upcomingPayments.emptyFilteredTitle
              : t.upcomingPayments.emptyTitle
          }
          description={
            filtersActive
              ? t.upcomingPayments.emptyFilteredDescription
              : t.upcomingPayments.emptyDescription
          }
          icon={
            filtersActive ? (
              <CalendarClock className="h-6 w-6" />
            ) : (
              <CheckCircle2 className="h-6 w-6 text-emerald-600" />
            )
          }
          action={
            filtersActive ? (
              <button
                type="button"
                onClick={handleClearFilters}
                className="rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                {t.upcomingPayments.clearFilters}
              </button>
            ) : undefined
          }
        />
      ) : (
        <div className={loading ? "opacity-60 transition-opacity" : ""}>
          {/* Desktop Table */}
          <div className="hidden overflow-hidden rounded-xl border border-slate-200 md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/80 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">{t.upcomingPayments.columns.customer}</th>
                    <th className="px-4 py-3">{t.upcomingPayments.columns.saleRef}</th>
                    <th className="px-3 py-3 text-center">
                      {t.upcomingPayments.columns.installment}
                    </th>
                    <th className="px-4 py-3">
                      <button
                        type="button"
                        onClick={toggleSortDir}
                        className="inline-flex items-center gap-1 uppercase tracking-wider hover:text-slate-900"
                      >
                        <span>{t.upcomingPayments.columns.dueDate}</span>
                        {sortDir === "asc" ? (
                          <ArrowUp className="h-3.5 w-3.5 text-indigo-600" />
                        ) : (
                          <ArrowDown className="h-3.5 w-3.5 text-indigo-600" />
                        )}
                      </button>
                    </th>
                    <th className="px-4 py-3 text-right">
                      {t.upcomingPayments.columns.originalAmount}
                    </th>
                    <th className="px-4 py-3 text-right">
                      {t.upcomingPayments.columns.paidAmount}
                    </th>
                    <th className="px-4 py-3 text-right">
                      {t.upcomingPayments.columns.remainingAmount}
                    </th>
                    <th className="px-4 py-3">{t.upcomingPayments.columns.status}</th>
                    <th className="px-4 py-3 text-right">
                      {t.upcomingPayments.columns.actions}
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((item) => {
                    const isOverdue = isOverdueRowHighlighted(item);
                    const { primaryRef, secondaryName } = formatUpcomingSaleReference(
                      item,
                      locale
                    );
                    const progress = formatInstallmentProgress(
                      item.installmentNumber,
                      item.totalInstallments
                    );
                    const wasAdjusted =
                      Number(item.originalAmount) !== Number(item.amount);

                    return (
                      <tr
                        key={item.installmentId}
                        className={
                          isOverdue
                            ? "border-l-2 border-l-rose-400 bg-rose-50/45 transition-colors hover:bg-rose-50/70"
                            : "transition-colors hover:bg-slate-50/70"
                        }
                      >
                        <td className="px-4 py-3 font-semibold text-slate-900">
                          <Link
                            href={`/customers/detail?id=${item.customerId}`}
                            className="hover:text-indigo-600"
                          >
                            {item.customerName}
                          </Link>
                        </td>
                        <td className="px-4 py-3">
                          <Link
                            href={`/reservations/detail?id=${item.saleId}`}
                            className="font-medium text-indigo-700 hover:underline"
                          >
                            {primaryRef}
                          </Link>
                          {secondaryName && (
                            <p className="max-w-[200px] truncate text-xs text-slate-500">
                              {secondaryName}
                            </p>
                          )}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-center font-medium text-slate-700">
                          {progress}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span
                              className={`whitespace-nowrap ${
                                isOverdue
                                  ? "font-semibold text-rose-700"
                                  : item.dueToday
                                    ? "font-semibold text-amber-800"
                                    : "text-slate-700"
                              }`}
                            >
                              {item.dueDate
                                ? formatDate(item.dueDate, locale)
                                : t.upcomingPayments.noDueDate}
                            </span>
                            {isOverdue && item.daysOverdue > 0 && (
                              <span className="rounded-md bg-rose-100/80 px-1.5 py-0.5 text-[10px] font-semibold text-rose-700">
                                {item.daysOverdue} {t.upcomingPayments.daysOverdue}
                              </span>
                            )}
                          </div>
                        </td>
                        <td className="tabular-nums px-4 py-3 text-right text-slate-600">
                          {formatCurrency(item.originalAmount)}
                          {wasAdjusted && (
                            <p className="text-[10px] text-slate-400">
                              ({formatCurrency(item.amount)})
                            </p>
                          )}
                        </td>
                        <td className="tabular-nums px-4 py-3 text-right font-medium text-emerald-700">
                          {formatCurrency(item.paidAmount)}
                        </td>
                        <td className="tabular-nums px-4 py-3 text-right font-bold text-slate-900">
                          {formatCurrency(item.outstandingBalance)}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex flex-wrap items-center gap-1">
                            <EnumBadge
                              category="upcomingPaymentStatus"
                              value={item.paymentStatus}
                            />
                            {item.overdue && item.partiallyPaid && (
                              <StatusBadge
                                label={t.enums.upcomingPaymentStatus.PARTIALLY_PAID}
                                tone="info"
                                dot={false}
                              />
                            )}
                            {item.dueToday &&
                              item.partiallyPaid &&
                              !item.overdue && (
                                <StatusBadge
                                  label={t.enums.upcomingPaymentStatus.DUE_TODAY}
                                  tone="warning"
                                  dot={false}
                                />
                              )}
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex items-center justify-end gap-1">
                            <button
                              type="button"
                              onClick={() => openPayModal(item)}
                              title={t.upcomingPayments.registerPayment}
                              className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                            >
                              <CreditCard className="h-3.5 w-3.5" />
                              <span className="hidden xl:inline">
                                {t.upcomingPayments.payShort}
                              </span>
                            </button>
                            <CustomerWhatsAppButton
                              customerPhone={item.customerWhatsapp}
                              customerName={item.customerName}
                              compact
                            />
                            <Link
                              href={`/reservations/detail?id=${item.saleId}`}
                              title={t.upcomingPayments.viewDetails}
                              aria-label={`${t.upcomingPayments.viewDetails} - ${primaryRef}`}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50"
                            >
                              <ExternalLink className="h-3.5 w-3.5" />
                            </Link>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          {/* Mobile Cards */}
          <div className="space-y-3 md:hidden">
            {items.map((item) => {
              const isOverdue = isOverdueRowHighlighted(item);
              const { primaryRef, secondaryName } = formatUpcomingSaleReference(
                item,
                locale
              );
              const progress = formatInstallmentProgress(
                item.installmentNumber,
                item.totalInstallments
              );

              return (
                <article
                  key={item.installmentId}
                  className={`rounded-xl border border-slate-200 p-4 shadow-xs ${
                    isOverdue
                      ? "border-l-4 border-l-rose-500 bg-rose-50/25"
                      : "bg-white"
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <Link
                        href={`/customers/detail?id=${item.customerId}`}
                        className="block truncate text-sm font-bold text-slate-900 hover:text-indigo-600"
                      >
                        {item.customerName}
                      </Link>
                      <p className="text-xs text-slate-500">
                        <Link
                          href={`/reservations/detail?id=${item.saleId}`}
                          className="font-medium text-indigo-700 hover:underline"
                        >
                          {primaryRef}
                        </Link>
                        {" · "}
                        {t.upcomingPayments.columns.installment} {progress}
                      </p>
                      {secondaryName && (
                        <p className="truncate text-xs text-slate-400">
                          {secondaryName}
                        </p>
                      )}
                    </div>
                    <div className="flex shrink-0 flex-col items-end gap-1">
                      <EnumBadge
                        category="upcomingPaymentStatus"
                        value={item.paymentStatus}
                      />
                      {item.overdue && item.partiallyPaid && (
                        <StatusBadge
                          label={t.enums.upcomingPaymentStatus.PARTIALLY_PAID}
                          tone="info"
                          dot={false}
                        />
                      )}
                      {item.dueToday && item.partiallyPaid && !item.overdue && (
                        <StatusBadge
                          label={t.enums.upcomingPaymentStatus.DUE_TODAY}
                          tone="warning"
                          dot={false}
                        />
                      )}
                    </div>
                  </div>

                  <div className="mt-2.5 flex flex-wrap items-center gap-1.5 text-xs">
                    <span className="text-slate-500">
                      {t.upcomingPayments.columns.dueDate}:
                    </span>
                    <span
                      className={
                        isOverdue
                          ? "font-semibold text-rose-700"
                          : item.dueToday
                            ? "font-semibold text-amber-800"
                            : "font-medium text-slate-700"
                      }
                    >
                      {item.dueDate
                        ? formatDate(item.dueDate, locale)
                        : t.upcomingPayments.noDueDate}
                    </span>
                    {isOverdue && item.daysOverdue > 0 && (
                      <span className="rounded bg-rose-100 px-1.5 py-0.5 text-[10px] font-semibold text-rose-700">
                        {item.daysOverdue} {t.upcomingPayments.daysOverdue}
                      </span>
                    )}
                  </div>

                  <div className="mt-3 grid grid-cols-3 gap-2 rounded-lg bg-slate-50/80 p-2.5 text-xs">
                    <div>
                      <p className="text-[10px] uppercase tracking-wide text-slate-400">
                        {t.upcomingPayments.columns.originalAmount}
                      </p>
                      <p className="tabular-nums font-medium text-slate-700">
                        {formatCurrency(item.originalAmount)}
                      </p>
                    </div>
                    <div>
                      <p className="text-[10px] uppercase tracking-wide text-slate-400">
                        {t.upcomingPayments.columns.paidAmount}
                      </p>
                      <p className="tabular-nums font-medium text-emerald-700">
                        {formatCurrency(item.paidAmount)}
                      </p>
                    </div>
                    <div className="text-right">
                      <p className="text-[10px] uppercase tracking-wide text-slate-400">
                        {t.upcomingPayments.columns.remainingAmount}
                      </p>
                      <p className="tabular-nums font-bold text-slate-900">
                        {formatCurrency(item.outstandingBalance)}
                      </p>
                    </div>
                  </div>

                  <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => openPayModal(item)}
                      className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                    >
                      <CreditCard className="h-3.5 w-3.5" />
                      <span>{t.upcomingPayments.payShort}</span>
                    </button>
                    <CustomerWhatsAppButton
                      customerPhone={item.customerWhatsapp}
                      customerName={item.customerName}
                      compact
                    />
                    <Link
                      href={`/reservations/detail?id=${item.saleId}`}
                      className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <ExternalLink className="h-3.5 w-3.5" />
                      <span>{t.upcomingPayments.viewDetails}</span>
                    </Link>
                  </div>
                </article>
              );
            })}
          </div>

          {/* Pagination */}
          {totalElements > 0 && (
            <div className="mt-4 flex flex-col gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex flex-wrap items-center gap-3">
                <span>
                  {t.common.showingResults}{" "}
                  <strong className="tabular-nums text-slate-900">
                    {rangeStart}–{rangeEnd}
                  </strong>{" "}
                  {t.common.of}{" "}
                  <strong className="tabular-nums text-slate-900">
                    {totalElements}
                  </strong>
                </span>
                <label className="inline-flex items-center gap-1.5">
                  <span>{t.upcomingPayments.itemsPerPage}:</span>
                  <select
                    value={size}
                    onChange={(e) => {
                      setSize(Number(e.target.value));
                      setPage(0);
                    }}
                    aria-label={t.upcomingPayments.itemsPerPage}
                    className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs font-semibold text-slate-700"
                  >
                    {[10, 20, 50].map((opt) => (
                      <option key={opt} value={opt}>
                        {opt}
                      </option>
                    ))}
                  </select>
                </label>
              </div>

              <div className="flex items-center justify-between gap-2 sm:justify-end">
                <button
                  type="button"
                  disabled={page <= 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  {t.common.previous}
                </button>
                <span className="tabular-nums font-medium text-slate-700">
                  {t.common.page} {totalPages === 0 ? 0 : page + 1} {t.common.of}{" "}
                  {totalPages}
                </span>
                <button
                  type="button"
                  disabled={totalPages === 0 || page + 1 >= totalPages}
                  onClick={() => setPage((p) => p + 1)}
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  {t.common.next}
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      <RegisterPaymentModal
        target={payTarget}
        onClose={() => setPayTarget(null)}
        onSuccess={handlePaymentSuccess}
      />
    </div>
  );
}
