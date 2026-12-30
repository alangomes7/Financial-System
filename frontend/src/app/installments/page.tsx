"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { CalendarClock, CreditCard, ExternalLink } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { UpcomingPaymentsTable } from "@/components/payments/UpcomingPaymentsTable";
import { installmentsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency, formatDate, formatSaleInstallmentLabel } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { InstallmentResponse, InstallmentStatus } from "@/types/api";

function InstallmentsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as InstallmentStatus | null) || "";
  const overdueOnlyParam = searchParams.get("overdueOnly") === "true";
  const saleIdParam = searchParams.get("saleId") || "";
  const tabParam = searchParams.get("tab");
  const hasLegacyFilter = Boolean(statusParam || overdueOnlyParam || saleIdParam);
  const activeTab: "upcoming" | "all" =
    tabParam === "all" || (tabParam !== "upcoming" && hasLegacyFilter)
      ? "all"
      : "upcoming";

  const [installments, setInstallments] = useState<InstallmentResponse[]>([]);
  const requestKey = `${saleIdParam}:${statusParam}:${overdueOnlyParam}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;
  const [payTarget, setPayTarget] = useState<PayableInstallmentTarget | null>(null);

  const fetchInstallments = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const res = await installmentsApi.list({
          saleId: saleIdParam || undefined,
          status: statusParam || undefined,
          overdueOnly: overdueOnlyParam || undefined,
        });
        if (!isActive()) return;
        setInstallments(res);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [overdueOnlyParam, requestKey, saleIdParam, statusParam, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const res = await installmentsApi.list({
          saleId: saleIdParam || undefined,
          status: statusParam || undefined,
          overdueOnly: overdueOnlyParam || undefined,
        });
        if (!active) return;
        setInstallments(res);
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
  }, [overdueOnlyParam, requestKey, saleIdParam, statusParam, toast, t.common.unexpectedError]);

  const loadInstallments = useCallback(async () => {
    setReloading(true);
    try {
      await fetchInstallments();
    } finally {
      setReloading(false);
    }
  }, [fetchInstallments]);

  const setFilter = (nextStatus: string, overdueOnly: boolean) => {
    const qs = new URLSearchParams();
    qs.set("tab", "all");
    if (saleIdParam) qs.set("saleId", saleIdParam);
    if (overdueOnly) {
      qs.set("overdueOnly", "true");
    } else if (nextStatus) {
      qs.set("status", nextStatus);
    }
    const str = qs.toString();
    router.replace(str ? `/installments?${str}` : "/installments");
  };

  const switchTab = (nextTab: "upcoming" | "all") => {
    if (nextTab === "upcoming") {
      router.replace("/installments");
    } else {
      router.replace("/installments?tab=all");
    }
  };

  const activePill = overdueOnlyParam ? "OVERDUE_ONLY" : statusParam || "ALL";

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.installments.title}
        subtitle={t.installments.subtitle}
      />

      <div className="mb-5 flex w-fit flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
        <button
          type="button"
          onClick={() => switchTab("upcoming")}
          className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition sm:text-sm ${
            activeTab === "upcoming"
              ? "bg-indigo-600 text-white shadow-xs"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          {t.upcomingPayments.tabUpcoming}
        </button>
        <button
          type="button"
          onClick={() => switchTab("all")}
          className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition sm:text-sm ${
            activeTab === "all"
              ? "bg-indigo-600 text-white shadow-xs"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          {t.upcomingPayments.tabAllInstallments}
        </button>
      </div>

      {activeTab === "upcoming" ? (
        <UpcomingPaymentsTable />
      ) : (
        <>
      <div className="mb-5 flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1 w-fit">
        {[
          { id: "ALL", label: t.common.all, status: "", overdue: false },
          { id: "OVERDUE_ONLY", label: t.installments.overdueOnly, status: "", overdue: true },
          { id: "PENDING", label: t.enums.installmentStatus.PENDING, status: "PENDING", overdue: false },
          {
            id: "PARTIALLY_PAID",
            label: t.enums.installmentStatus.PARTIALLY_PAID,
            status: "PARTIALLY_PAID",
            overdue: false,
          },
          { id: "PAID", label: t.enums.installmentStatus.PAID, status: "PAID", overdue: false },
        ].map((pill) => (
          <button
            key={pill.id}
            type="button"
            onClick={() => setFilter(pill.status, pill.overdue)}
            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition sm:text-sm ${
              activePill === pill.id
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            {pill.label}
          </button>
        ))}
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : installments.length === 0 ? (
        <EmptyState title={t.common.noData} icon={<CalendarClock className="h-6 w-6" />} />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.installments.installmentNumber}</th>
                    <th className="px-4 py-3.5">{t.installments.dueDate}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5 text-right">{t.installments.originalAmount}</th>
                    <th className="px-4 py-3.5 text-right">{t.installments.paidAmount}</th>
                    <th className="px-4 py-3.5 text-right">
                      {t.installments.outstandingBalance}
                    </th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {installments.map((inst) => (
                    <tr key={inst.id} className="hover:bg-slate-50/70">
                      <td className="tabular-nums px-5 py-3.5 font-semibold text-slate-900">
                        <Link
                          href={`/reservations/detail?id=${inst.saleId}`}
                          className="hover:text-indigo-600"
                        >
                          {formatSaleInstallmentLabel(
                            {
                              saleNumber: inst.saleNumber,
                              saleId: inst.saleId,
                              installmentNumber: inst.installmentNumber,
                              totalInstallments: inst.totalInstallments,
                            },
                            locale
                          )}
                        </Link>
                      </td>
                      <td className="px-4 py-3.5 text-slate-700">
                        {formatDate(inst.dueDate, locale)}
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <EnumBadge category="installmentStatus" value={inst.status} />
                          {inst.overdue && inst.status === "PARTIALLY_PAID" && (
                            <StatusBadge label={t.installments.overdueAlert} tone="danger" />
                          )}
                        </div>
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right text-slate-700">
                        {formatCurrency(inst.amount)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right text-emerald-700">
                        {formatCurrency(inst.paidAmount)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-bold text-slate-900">
                        {formatCurrency(inst.outstandingBalance)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          {Number(inst.outstandingBalance) > 0 && (
                            <button
                              type="button"
                              onClick={() =>
                                setPayTarget({
                                  saleId: inst.saleId,
                                  installmentId: inst.id,
                                  installmentNumber: inst.installmentNumber,
                                  installmentLabel: formatSaleInstallmentLabel(
                                    {
                                      saleNumber: inst.saleNumber,
                                      saleId: inst.saleId,
                                      installmentNumber: inst.installmentNumber,
                                      totalInstallments: inst.totalInstallments,
                                    },
                                    locale
                                  ),
                                  outstandingBalance: inst.outstandingBalance,
                                })
                              }
                              className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
                            >
                              <CreditCard className="h-3.5 w-3.5" />
                              <span>{t.installments.registerPayment}</span>
                            </button>
                          )}
                          <Link
                            href={`/reservations/detail?id=${inst.saleId}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50"
                          >
                            <ExternalLink className="h-3.5 w-3.5" />
                            <span>{t.installments.viewSale}</span>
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
            {installments.map((inst) => (
              <div
                key={inst.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-semibold text-slate-900">
                      {formatSaleInstallmentLabel(
                        {
                          saleNumber: inst.saleNumber,
                          saleId: inst.saleId,
                          installmentNumber: inst.installmentNumber,
                          totalInstallments: inst.totalInstallments,
                        },
                        locale
                      )}
                    </p>
                    <p className="text-xs text-slate-500">
                      {t.installments.dueDate}: {formatDate(inst.dueDate, locale)}
                    </p>
                  </div>
                  <EnumBadge category="installmentStatus" value={inst.status} />
                </div>
                <div className="mt-3 flex items-center justify-between text-xs">
                  <span className="text-slate-500">
                    {t.installments.originalAmount}: {formatCurrency(inst.amount)}
                  </span>
                  <span className="tabular-nums text-sm font-bold text-slate-900">
                    {formatCurrency(inst.outstandingBalance)}
                  </span>
                </div>
                <div className="mt-3 flex flex-wrap justify-end gap-2">
                  {Number(inst.outstandingBalance) > 0 && (
                    <button
                      type="button"
                      onClick={() =>
                        setPayTarget({
                          saleId: inst.saleId,
                          installmentId: inst.id,
                          installmentNumber: inst.installmentNumber,
                          installmentLabel: formatSaleInstallmentLabel(
                            {
                              saleNumber: inst.saleNumber,
                              saleId: inst.saleId,
                              installmentNumber: inst.installmentNumber,
                              totalInstallments: inst.totalInstallments,
                            },
                            locale
                          ),
                          outstandingBalance: inst.outstandingBalance,
                        })
                      }
                      className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white"
                    >
                      {t.installments.registerPayment}
                    </button>
                  )}
                  <Link
                    href={`/reservations/detail?id=${inst.saleId}`}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700"
                  >
                    {t.installments.viewSale}
                  </Link>
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      <RegisterPaymentModal
        target={payTarget}
        onClose={() => setPayTarget(null)}
        onSuccess={loadInstallments}
      />
        </>
      )}
    </AppShell>
  );
}

export default function InstallmentsPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <InstallmentsContent />
    </Suspense>
  );
}
