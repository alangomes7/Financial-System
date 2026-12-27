"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import {
  AlertTriangle,
  ArrowLeft,
  BookmarkCheck,
  CreditCard,
  DollarSign,
  ShoppingCart,
  Wallet,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { customersApi, reconciliationApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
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
  formatSaleInstallmentLabel,
  formatSalePaymentLabel,
  isDirectSalleRecord,
  isSalleRecord,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerCreditResponse,
  CustomerDebitResponse,
  CustomerFinancialHistoryResponse,
  CustomerResponse,
  FinancialSourceType,
  ReservationResponse,
} from "@/types/api";

function CustomerDetailContent() {
  const searchParams = useSearchParams();
  const customerId = searchParams.get("id") || "";
  const { locale, t } = useLocale();
  const toast = useToast();

  const [customer, setCustomer] = useState<CustomerResponse | null>(null);
  const [history, setHistory] = useState<CustomerFinancialHistoryResponse | null>(null);
  const [reservations, setReservations] = useState<ReservationResponse[]>([]);
  const [activeTab, setActiveTab] = useState<"sales" | "reservations" | "payments" | "credits">("sales");
  const shouldFetch = Boolean(customerId);
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || (shouldFetch && loadedKey !== customerId);

  const [applyCreditTarget, setApplyCreditTarget] = useState<CustomerCreditResponse | null>(null);
  const [creditTargetKey, setCreditTargetKey] = useState("");
  const [creditAmount, setCreditAmount] = useState("");
  const [creditNotes, setCreditNotes] = useState("");
  const [creditSubmitting, setCreditSubmitting] = useState(false);

  const [settleDebitTarget, setSettleDebitTarget] = useState<CustomerDebitResponse | null>(null);
  const [debitAmount, setDebitAmount] = useState("");
  const [debitNotes, setDebitNotes] = useState("");
  const [debitSubmitting, setDebitSubmitting] = useState(false);

  const fetchData = useCallback(
    async (isActive: () => boolean = () => true) => {
      if (!customerId) return;
      try {
        const [hist, resList] = await Promise.all([
          customersApi.financialHistory(customerId),
          reservationsApi.list({ customerId }).catch(() => [] as ReservationResponse[]),
        ]);
        if (!isActive()) return;
        setHistory(hist);
        setReservations(resList);
        try {
          const cust = await customersApi.get(customerId);
          if (!isActive()) return;
          setCustomer(cust);
        } catch {
          if (!isActive()) return;
          setCustomer(null);
        }
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(customerId);
        }
      }
    },
    [customerId, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    if (!shouldFetch) return;
    let active = true;
    async function load() {
      try {
        const [hist, resList] = await Promise.all([
          customersApi.financialHistory(customerId),
          reservationsApi.list({ customerId }).catch(() => [] as ReservationResponse[]),
        ]);
        if (!active) return;
        setHistory(hist);
        setReservations(resList);
        try {
          const cust = await customersApi.get(customerId);
          if (!active) return;
          setCustomer(cust);
        } catch {
          if (!active) return;
          setCustomer(null);
        }
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoadedKey(customerId);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [customerId, shouldFetch, toast, t.common.unexpectedError]);

  const loadData = useCallback(async () => {
    if (!customerId) return;
    setReloading(true);
    try {
      await fetchData();
    } finally {
      setReloading(false);
    }
  }, [customerId, fetchData]);

  const credits = history?.credits ?? [];
  const debits = history?.debits ?? [];
  const adjustments = history?.reconciliationAdjustments ?? [];

  const salleRecords = reservations.filter((r) => isSalleRecord(r));
  const activeReservationRecords = reservations.filter((r) => !isSalleRecord(r));
  const unifiedPaymentRows = (() => {
    const seenIds = new Set<string>();
    const rows: Array<{
      kind: "SALE" | "RESERVATION";
      id: string;
      href: string | null;
      paymentLabel: string;
      installmentLabel: string;
      paymentDate: string;
      paymentMethod: (typeof reservations)[number]["payments"][number]["paymentMethod"];
      status: (typeof reservations)[number]["payments"][number]["status"];
      transactionReference: string | null;
      amount: number;
    }> = [];
    for (const res of reservations) {
      const resIsSalle = isSalleRecord(res);
      for (const p of res.payments) {
        if (seenIds.has(p.id)) continue;
        seenIds.add(p.id);
        rows.push({
          kind: resIsSalle ? "SALE" : "RESERVATION",
          id: p.id,
          href: `/reservations/detail?id=${res.id}`,
          paymentLabel: resIsSalle
            ? formatSalePaymentLabel(
                {
                  saleNumber: p.reservationNumber ?? res.reservationNumber,
                  saleId: res.id,
                  paymentNumber: p.paymentNumber,
                  expectedPayments: p.expectedPayments,
                },
                locale
              )
            : formatReservationPaymentLabel(
                {
                  reservationNumber: p.reservationNumber ?? res.reservationNumber,
                  reservationId: res.id,
                  paymentNumber: p.paymentNumber,
                  expectedPayments: p.expectedPayments,
                },
                locale
              ),
          installmentLabel:
            p.installmentNumber != null
              ? resIsSalle
                ? formatSaleInstallmentLabel(
                    {
                      saleNumber: p.reservationNumber ?? res.reservationNumber,
                      saleId: res.id,
                      installmentNumber: p.installmentNumber,
                      totalInstallments: p.totalInstallments ?? res.installments?.length,
                    },
                    locale
                  )
                : formatReservationInstallmentLabel(
                    {
                      reservationNumber: p.reservationNumber ?? res.reservationNumber,
                      reservationId: res.id,
                      installmentNumber: p.installmentNumber,
                      totalInstallments: p.totalInstallments ?? res.installments?.length,
                    },
                    locale
                  )
              : t.reservations.unassignedPayment,
          paymentDate: p.paymentDate,
          paymentMethod: p.paymentMethod,
          status: p.status,
          transactionReference: p.transactionReference,
          amount: p.amount,
        });
      }
    }
    for (const p of history?.payments ?? []) {
      if (seenIds.has(p.id)) continue;
      seenIds.add(p.id);
      rows.push({
        kind: "SALE",
        id: p.id,
        href: p.saleId ? `/reservations/detail?id=${p.saleId}` : null,
        paymentLabel: formatSalePaymentLabel(
          {
            saleNumber: p.saleNumber,
            saleId: p.saleId,
            paymentNumber: p.paymentNumber,
            expectedPayments: p.expectedPayments,
          },
          locale
        ),
        installmentLabel:
          p.installmentNumber != null || p.saleId
            ? formatSaleInstallmentLabel(
                {
                  saleNumber: p.saleNumber,
                  saleId: p.saleId,
                  installmentNumber: p.installmentNumber,
                  totalInstallments: p.totalInstallments,
                },
                locale
              )
            : "—",
        paymentDate: p.paymentDate,
        paymentMethod: p.paymentMethod,
        status: p.status,
        transactionReference: p.transactionReference,
        amount: p.amount,
      });
    }
    return rows.sort(
      (a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime()
    );
  })();
  const openTargets: Array<{ key: string; type: FinancialSourceType; id: string; label: string; balance: number }> =
    reservations
      .filter((r) => r.status !== "CANCELLED" && r.outstandingBalance > 0)
      .map((r) => ({
        key: `RESERVATION:${r.id}`,
        type: "RESERVATION" as const,
        id: r.id,
        label: `${r.status === "SALLE" ? "Salle" : "Reservation"} ${formatReferenceNumber(r.reservationNumber, r.id)} (${formatCurrency(r.outstandingBalance)})`,
        balance: r.outstandingBalance,
      }));

  const handleApplyCredit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!applyCreditTarget || !creditTargetKey) return;
    const [targetType, targetId] = creditTargetKey.split(":") as [FinancialSourceType, string];
    setCreditSubmitting(true);
    try {
      await reconciliationApi.applyCredit(applyCreditTarget.id, {
        targetType,
        targetId,
        amount: Number(creditAmount),
        notes: creditNotes.trim() || null,
      });
      toast.success(t.reconciliation.creditAppliedToast);
      setApplyCreditTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setCreditSubmitting(false);
    }
  };

  const handleSettleDebit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!settleDebitTarget) return;
    setDebitSubmitting(true);
    try {
      await reconciliationApi.settleDebit(settleDebitTarget.id, {
        amount: Number(debitAmount),
        notes: debitNotes.trim() || null,
      });
      toast.success(t.reconciliation.debitSettledToast);
      setSettleDebitTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDebitSubmitting(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <div className="no-print mb-4">
        <Link
          href="/customers"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>{t.common.back}</span>
        </Link>
      </div>

      {!customerId ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600">
          {t.desktop.missingRecordId}
        </div>
      ) : loading && !history ? (
        <LoadingSkeleton rows={5} />
      ) : history ? (
        <div className="space-y-6">
          <PageHeader
            title={history.customerName}
            subtitle={`CPF: ${formatCpf(history.customerCpf)} · ${t.customers.historySubtitle}`}
            actions={
              <div className="flex flex-wrap items-center gap-2">
                {!history.deleted ? (
                  <>
                    <Link
                      href={`/reservations?new=1&mode=reservation&customerId=${history.customerId}`}
                      className="no-print inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-white px-4 py-2 text-sm font-semibold text-indigo-700 hover:bg-indigo-50"
                    >
                      <BookmarkCheck className="h-4 w-4" />
                      <span>{t.customers.newReservationForCustomer}</span>
                    </Link>
                    <Link
                      href={`/reservations?new=1&mode=salle&customerId=${history.customerId}`}
                      className="no-print inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2 text-sm font-semibold text-white hover:bg-violet-700"
                    >
                      <ShoppingCart className="h-4 w-4" />
                      <span>{t.reservations.newSalle}</span>
                    </Link>
                  </>
                ) : (
                  <StatusBadge label={t.customers.deletedBadge} tone="neutral" />
                )}
              </div>
            }
          />

          <div className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-4 text-sm sm:flex-row sm:items-center">
            <CustomerAvatar
              customerId={history.customerId}
              name={history.customerName}
              photo={customer?.photo}
              updatedAt={customer?.updatedAt}
              size="xl"
            />
            {customer ? (
              <div className="grid flex-1 grid-cols-1 gap-3 sm:grid-cols-3">
                <div>
                  <p className="text-xs font-semibold uppercase text-slate-400">
                    {t.customers.whatsapp}
                  </p>
                  <p className="mt-0.5 font-medium text-slate-800">
                    {formatPhone(customer.whatsapp)}
                  </p>
                </div>
                <div className="sm:col-span-2">
                  <p className="text-xs font-semibold uppercase text-slate-400">
                    {t.customers.address}
                  </p>
                  <p className="mt-0.5 font-medium text-slate-800">
                    {formatAddressLine(customer.address)}
                  </p>
                </div>
              </div>
            ) : (
              <p className="text-sm font-medium text-slate-600">{history.customerName}</p>
            )}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
            <KpiCard
              label={t.dashboard.totalSales}
              value={formatCurrency(history.totalSalesAmount)}
              hint={`${history.confirmedSalesCount} ${t.dashboard.confirmedSales} · ${history.cancelledSalesCount} ${t.customers.cancelledSales}`}
              icon={<ShoppingCart className="h-5 w-5" />}
              accent="indigo"
            />
            <KpiCard
              label={t.customers.totalPaid}
              value={formatCurrency(history.totalPaidAmount)}
              icon={<DollarSign className="h-5 w-5" />}
              accent="emerald"
            />
            <KpiCard
              label={t.dashboard.outstandingBalance}
              value={formatCurrency(history.totalOutstandingBalance)}
              icon={<Wallet className="h-5 w-5" />}
              accent="amber"
            />
            <KpiCard
              label={t.dashboard.overdueAmount}
              value={formatCurrency(history.overdueAmount)}
              hint={`${history.overdueInstallmentsCount} ${t.dashboard.overdueCount}`}
              icon={<AlertTriangle className="h-5 w-5" />}
              accent="rose"
            />
            <KpiCard
              label={t.reconciliation.availableCredits}
              value={formatCurrency(history.totalAvailableCredits ?? 0)}
              icon={<DollarSign className="h-5 w-5" />}
              accent="emerald"
            />
            <KpiCard
              label={t.reconciliation.outstandingDebits}
              value={formatCurrency(history.totalOutstandingDebits ?? 0)}
              icon={<AlertTriangle className="h-5 w-5" />}
              accent="rose"
            />
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex items-center gap-2 border-b border-slate-200 pb-3">
              <button
                type="button"
                onClick={() => setActiveTab("sales")}
                className={`inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-semibold transition ${
                  activeTab === "sales"
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100"
                }`}
              >
                <ShoppingCart className="h-4 w-4" />
                <span>
                  {t.customers.salesTab} ({salleRecords.length})
                </span>
              </button>
              <button
                type="button"
                onClick={() => setActiveTab("reservations")}
                className={`inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-semibold transition ${
                  activeTab === "reservations"
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100"
                }`}
              >
                <BookmarkCheck className="h-4 w-4" />
                <span>
                  {t.customers.reservationsTab} ({activeReservationRecords.length})
                </span>
              </button>
              <button
                type="button"
                onClick={() => setActiveTab("payments")}
                className={`inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-semibold transition ${
                  activeTab === "payments"
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100"
                }`}
              >
                <CreditCard className="h-4 w-4" />
                <span>
                  {t.customers.paymentsTab} ({unifiedPaymentRows.length})
                </span>
              </button>
              <button
                type="button"
                onClick={() => setActiveTab("credits")}
                className={`inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-semibold transition ${
                  activeTab === "credits"
                    ? "bg-indigo-50 text-indigo-700"
                    : "text-slate-600 hover:bg-slate-100"
                }`}
              >
                <Wallet className="h-4 w-4" />
                <span>
                  {t.reconciliation.creditsTab} ({credits.length + debits.length})
                </span>
              </button>
            </div>

            {activeTab === "credits" ? (
              <div className="space-y-6">
                <div>
                  <h3 className="mb-3 text-sm font-bold text-slate-900">
                    {t.reconciliation.creditsSectionTitle}
                  </h3>
                  {credits.length === 0 ? (
                    <p className="rounded-xl border border-dashed border-slate-200 p-4 text-center text-sm text-slate-500">
                      {t.reconciliation.noCredits}
                    </p>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full min-w-[600px] text-left text-sm">
                        <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                          <tr>
                            <th className="py-2 pr-3">{t.reconciliation.source}</th>
                            <th className="px-3 py-2">{t.common.status}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.original}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.consumed}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.available}</th>
                            <th className="no-print py-2 pl-3 text-right">{t.common.actions}</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                          {credits.map((c) => {
                            const canApply =
                              c.availableAmount > 0 &&
                              (c.status === "AVAILABLE" || c.status === "PARTIALLY_CONSUMED");
                            return (
                              <tr key={c.id} className="hover:bg-slate-50/70">
                                <td className="py-2.5 pr-3 font-medium text-slate-800">
                                  {c.sourceType} · {formatDateTime(c.createdAt, locale)}
                                </td>
                                <td className="px-3 py-2.5">
                                  <StatusBadge
                                    label={c.status}
                                    tone={canApply ? "success" : "neutral"}
                                  />
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right text-slate-700">
                                  {formatCurrency(c.originalAmount)}
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right text-slate-600">
                                  {formatCurrency(c.consumedAmount)}
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right font-semibold text-emerald-700">
                                  {formatCurrency(c.availableAmount)}
                                </td>
                                <td className="no-print py-2.5 pl-3 text-right">
                                  {canApply ? (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setApplyCreditTarget(c);
                                        setCreditTargetKey(openTargets[0]?.key ?? "");
                                        setCreditAmount(Number(c.availableAmount).toFixed(2));
                                        setCreditNotes("");
                                      }}
                                      className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                                    >
                                      {t.reconciliation.applyCredit}
                                    </button>
                                  ) : (
                                    <span className="text-xs text-slate-400">—</span>
                                  )}
                                </td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>

                <div>
                  <h3 className="mb-3 text-sm font-bold text-slate-900">
                    {t.reconciliation.debitsSectionTitle}
                  </h3>
                  {debits.length === 0 ? (
                    <p className="rounded-xl border border-dashed border-slate-200 p-4 text-center text-sm text-slate-500">
                      {t.reconciliation.noDebits}
                    </p>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full min-w-[600px] text-left text-sm">
                        <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                          <tr>
                            <th className="py-2 pr-3">{t.reconciliation.source}</th>
                            <th className="px-3 py-2">{t.common.status}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.original}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.paid}</th>
                            <th className="px-3 py-2 text-right">{t.reconciliation.remaining}</th>
                            <th className="no-print py-2 pl-3 text-right">{t.common.actions}</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                          {debits.map((d) => {
                            const canSettle =
                              d.remainingBalance > 0 &&
                              (d.status === "OPEN" || d.status === "PARTIALLY_PAID");
                            return (
                              <tr key={d.id} className="hover:bg-slate-50/70">
                                <td className="py-2.5 pr-3 font-medium text-slate-800">
                                  {d.sourceType} · {formatDateTime(d.createdAt, locale)}
                                </td>
                                <td className="px-3 py-2.5">
                                  <StatusBadge
                                    label={d.status}
                                    tone={canSettle ? "danger" : "neutral"}
                                  />
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right text-slate-700">
                                  {formatCurrency(d.originalAmount)}
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right text-emerald-700">
                                  {formatCurrency(d.paidAmount)}
                                </td>
                                <td className="tabular-nums px-3 py-2.5 text-right font-semibold text-rose-700">
                                  {formatCurrency(d.remainingBalance)}
                                </td>
                                <td className="no-print py-2.5 pl-3 text-right">
                                  {canSettle ? (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setSettleDebitTarget(d);
                                        setDebitAmount(Number(d.remainingBalance).toFixed(2));
                                        setDebitNotes("");
                                      }}
                                      className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                                    >
                                      {t.reconciliation.settleDebit}
                                    </button>
                                  ) : (
                                    <span className="text-xs text-slate-400">—</span>
                                  )}
                                </td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>

                <div>
                  <h3 className="mb-3 text-sm font-bold text-slate-900">
                    {t.reconciliation.adjustmentsSectionTitle}
                  </h3>
                  {adjustments.length === 0 ? (
                    <p className="rounded-xl border border-dashed border-slate-200 p-4 text-center text-sm text-slate-500">
                      {t.reconciliation.noAdjustments}
                    </p>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full min-w-[600px] text-left text-sm">
                        <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                          <tr>
                            <th className="py-2 pr-3">{t.common.date}</th>
                            <th className="px-3 py-2">{t.reconciliation.source}</th>
                            <th className="px-3 py-2">{t.common.status}</th>
                            <th className="px-3 py-2">{t.common.notes}</th>
                            <th className="py-2 pl-3 text-right">{t.common.amount}</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                          {adjustments.map((a) => (
                            <tr key={a.id} className="hover:bg-slate-50/70">
                              <td className="py-2 pr-3 text-xs text-slate-600">
                                {formatDateTime(a.createdAt, locale)}
                              </td>
                              <td className="px-3 py-2 text-xs font-medium text-slate-700">
                                {a.sourceType}
                              </td>
                              <td className="px-3 py-2">
                                <StatusBadge label={a.adjustmentType} tone="neutral" />
                              </td>
                              <td className="px-3 py-2 text-xs text-slate-600">
                                {a.description || "—"}
                              </td>
                              <td className="tabular-nums py-2 pl-3 text-right font-semibold text-slate-900">
                                {formatCurrency(a.amount)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
            ) : activeTab === "sales" ? (
              salleRecords.length === 0 ? (
                <p className="py-8 text-center text-sm text-slate-500">{t.common.noData}</p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[640px] text-left text-sm">
                    <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                      <tr>
                        <th className="py-2.5 pr-3">{t.sales.saleDate}</th>
                        <th className="px-3 py-2.5">{t.sales.saleStatus}</th>
                        <th className="px-3 py-2.5">{t.sales.financialStatus}</th>
                        <th className="px-3 py-2.5 text-right">{t.sales.totalAmount}</th>
                        <th className="px-3 py-2.5 text-right">{t.sales.paidAmount}</th>
                        <th className="px-3 py-2.5 text-right">{t.sales.outstanding}</th>
                        <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {salleRecords.map((sale) => (
                        <tr key={sale.id} className="hover:bg-slate-50/70">
                          <td className="py-3 pr-3 font-medium text-slate-800">
                            <Link
                              href={`/reservations/detail?id=${sale.id}`}
                              className="hover:text-indigo-600"
                            >
                              <span className="font-semibold text-indigo-700">
                                {formatReferenceNumber(sale.reservationNumber, sale.id)}
                              </span>{" "}
                              · {formatDate(sale.reservationDate, locale)}
                            </Link>
                            {isDirectSalleRecord(sale) && (
                              <span className="ml-2 inline-flex items-center rounded bg-violet-50 px-1.5 py-0.5 text-[10px] font-semibold text-violet-700">
                                {t.reservations.directSalleBadge}
                              </span>
                            )}
                          </td>
                          <td className="px-3 py-3">
                            <EnumBadge category="reservationStatus" value={sale.status} />
                          </td>
                          <td className="px-3 py-3">
                            {sale.financialStatus && (
                              <EnumBadge
                                category="reservationFinancialStatus"
                                value={sale.financialStatus}
                              />
                            )}
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                            {formatCurrency(sale.totalAmount)}
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right text-emerald-700">
                            {formatCurrency(sale.paidAmount)}
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right text-amber-700">
                            {formatCurrency(sale.outstandingBalance)}
                          </td>
                          <td className="no-print py-3 pl-3 text-right">
                            <Link
                              href={`/reservations/detail?id=${sale.id}`}
                              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                            >
                              {t.common.details}
                            </Link>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )
            ) : activeTab === "reservations" ? (
              activeReservationRecords.length === 0 ? (
                <p className="py-8 text-center text-sm text-slate-500">{t.common.noData}</p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[680px] text-left text-sm">
                    <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                      <tr>
                        <th className="py-2.5 pr-3">{t.reservations.reservationDate}</th>
                        <th className="px-3 py-2.5">{t.reservations.status}</th>
                        <th className="px-3 py-2.5 text-right">{t.reservations.agreedTotal}</th>
                        <th className="px-3 py-2.5 text-right">{t.reservations.paidAmount}</th>
                        <th className="px-3 py-2.5 text-right">{t.reservations.outstandingBalance}</th>
                        <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {activeReservationRecords.map((res) => (
                        <tr key={res.id} className="hover:bg-slate-50/70">
                          <td className="py-3 pr-3 font-medium text-slate-800">
                            <Link
                              href={`/reservations/detail?id=${res.id}`}
                              className="hover:text-indigo-600"
                            >
                              <span className="font-semibold text-indigo-700">
                                {formatReferenceNumber(res.reservationNumber, res.id)}
                              </span>{" "}
                              · {formatDate(res.reservationDate, locale)}
                            </Link>
                          </td>
                          <td className="px-3 py-3">
                            <EnumBadge category="reservationStatus" value={res.status} />
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                            {formatCurrency(res.totalAmount)}
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right text-emerald-700">
                            {formatCurrency(res.paidAmount)}
                          </td>
                          <td className="tabular-nums px-3 py-3 text-right text-amber-700">
                            {formatCurrency(res.outstandingBalance)}
                          </td>
                          <td className="no-print py-3 pl-3 text-right">
                            <Link
                              href={`/reservations/detail?id=${res.id}`}
                              className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                            >
                              {t.common.details}
                            </Link>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )
            ) : unifiedPaymentRows.length === 0 ? (
              <p className="py-8 text-center text-sm text-slate-500">{t.common.noData}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.payments.paymentSequence}</th>
                      <th className="px-3 py-2.5">{t.payments.installmentColumn}</th>
                      <th className="px-3 py-2.5">{t.payments.paymentDate}</th>
                      <th className="px-3 py-2.5">{t.payments.paymentMethod}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5">{t.payments.transactionReference}</th>
                      <th className="py-2.5 pl-3 text-right">{t.common.amount}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {unifiedPaymentRows.map((row) => (
                        <tr key={`${row.kind}-${row.id}`} className="hover:bg-slate-50/70">
                          <td className="py-3 pr-3 font-semibold text-indigo-700">
                            {row.href ? (
                              <Link href={row.href} className="hover:underline">
                                {row.paymentLabel}
                              </Link>
                            ) : (
                              row.paymentLabel
                            )}
                          </td>
                          <td className="px-3 py-3 font-medium text-slate-800">
                            {row.installmentLabel}
                          </td>
                          <td className="px-3 py-3 text-slate-700">
                            {formatDateTime(row.paymentDate, locale)}
                          </td>
                          <td className="px-3 py-3">
                            <EnumBadge category="paymentMethod" value={row.paymentMethod} />
                          </td>
                          <td className="px-3 py-3">
                            <EnumBadge category="paymentStatus" value={row.status} />
                          </td>
                          <td className="px-3 py-3 text-slate-500">
                            {row.transactionReference || "—"}
                          </td>
                          <td className="tabular-nums py-3 pl-3 text-right font-semibold text-slate-900">
                            {formatCurrency(row.amount)}
                          </td>
                        </tr>
                      ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          <Modal
            open={Boolean(applyCreditTarget)}
            onClose={() => setApplyCreditTarget(null)}
            title={t.reconciliation.applyCreditTitle}
            footer={
              <>
                <button
                  type="button"
                  onClick={() => setApplyCreditTarget(null)}
                  disabled={creditSubmitting}
                  className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  {t.common.cancel}
                </button>
                <button
                  type="submit"
                  form="apply-credit-form"
                  disabled={creditSubmitting || openTargets.length === 0}
                  className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  {creditSubmitting ? t.common.saving : t.reconciliation.applyCredit}
                </button>
              </>
            }
          >
            <form id="apply-credit-form" onSubmit={handleApplyCredit} className="space-y-4">
              {openTargets.length === 0 ? (
                <p className="text-sm text-amber-700">{t.reconciliation.noOpenTargets}</p>
              ) : (
                <>
                  <FormField label={t.reconciliation.targetTransaction} required>
                    <select
                      value={creditTargetKey}
                      onChange={(e) => setCreditTargetKey(e.target.value)}
                      className={inputClassName}
                      required
                    >
                      {openTargets.map((target) => (
                        <option key={target.key} value={target.key}>
                          {target.label}
                        </option>
                      ))}
                    </select>
                  </FormField>
                  <FormField label={t.common.amount} required>
                    <input
                      type="number"
                      step="0.01"
                      min="0.01"
                      max={applyCreditTarget ? Number(applyCreditTarget.availableAmount) : undefined}
                      value={creditAmount}
                      onChange={(e) => setCreditAmount(e.target.value)}
                      className={`${inputClassName} tabular-nums`}
                      required
                    />
                  </FormField>
                  <FormField label={t.common.notes} hint={t.common.optional}>
                    <textarea
                      rows={2}
                      maxLength={1000}
                      value={creditNotes}
                      onChange={(e) => setCreditNotes(e.target.value)}
                      className={inputClassName}
                    />
                  </FormField>
                </>
              )}
            </form>
          </Modal>

          <Modal
            open={Boolean(settleDebitTarget)}
            onClose={() => setSettleDebitTarget(null)}
            title={t.reconciliation.settleDebitTitle}
            footer={
              <>
                <button
                  type="button"
                  onClick={() => setSettleDebitTarget(null)}
                  disabled={debitSubmitting}
                  className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  {t.common.cancel}
                </button>
                <button
                  type="submit"
                  form="settle-debit-form"
                  disabled={debitSubmitting}
                  className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  {debitSubmitting ? t.common.saving : t.reconciliation.settleDebit}
                </button>
              </>
            }
          >
            <form id="settle-debit-form" onSubmit={handleSettleDebit} className="space-y-4">
              <FormField label={t.common.amount} required>
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  max={settleDebitTarget ? Number(settleDebitTarget.remainingBalance) : undefined}
                  value={debitAmount}
                  onChange={(e) => setDebitAmount(e.target.value)}
                  className={`${inputClassName} tabular-nums`}
                  required
                />
              </FormField>
              <FormField label={t.common.notes} hint={t.common.optional}>
                <textarea
                  rows={2}
                  maxLength={1000}
                  value={debitNotes}
                  onChange={(e) => setDebitNotes(e.target.value)}
                  className={inputClassName}
                />
              </FormField>
            </form>
          </Modal>
        </div>
      ) : null}
    </AppShell>
  );
}

export default function CustomerDetailPage() {
  return (
    <Suspense
      fallback={
        <AppShell requiredRole="COMPANY_ACCOUNT">
          <LoadingSkeleton rows={5} />
        </AppShell>
      }
    >
      <CustomerDetailContent />
    </Suspense>
  );
}
