"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import {
  BookmarkCheck,
  CheckCircle2,
  DollarSign,
  Eye,
  FileDown,
  Plus,
  Trash2,
  Wallet,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { customersApi, productsApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { buildDatedFileName, saveDownloadedFile } from "@/lib/file-saver";
import { formatCurrency, formatDate } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  ProductResponse,
  ReservationResponse,
  ReservationStatus,
  ReservationSummaryResponse,
} from "@/types/api";

const STATUS_OPTIONS: Array<ReservationStatus | ""> = [
  "",
  "PENDING",
  "PARTIALLY_PAID",
  "FULLY_PAID",
  "DELIVERED",
  "CANCELLED",
];

interface DraftItemRow {
  key: string;
  productId: string;
  quantity: number;
}

function todayDateInput(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function ReservationsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as ReservationStatus | null) || "";
  const customerParam = searchParams.get("customerId") || "";
  const openNewParam = searchParams.get("new") === "1";

  const [reservations, setReservations] = useState<ReservationResponse[]>([]);
  const [summary, setSummary] = useState<ReservationSummaryResponse | null>(null);
  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [selectedCustomerId, setSelectedCustomerId] = useState("");
  const [reservationDate, setReservationDate] = useState(todayDateInput);
  const [expectedDeliveryDate, setExpectedDeliveryDate] = useState("");
  const [agreedTotal, setAgreedTotal] = useState("");
  const [notes, setNotes] = useState("");
  const [items, setItems] = useState<DraftItemRow[]>([
    { key: "row-1", productId: "", quantity: 1 },
  ]);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [listRes, sumRes, custRes, prodRes] = await Promise.all([
        reservationsApi.list({
          customerId: customerParam || undefined,
          status: statusParam || undefined,
        }),
        reservationsApi.summary(),
        customersApi.list(),
        productsApi.list(),
      ]);
      setReservations(listRes);
      setSummary(sumRes);
      setCustomers(custRes);
      setProducts(prodRes);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [customerParam, statusParam, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const openCreateModal = useCallback(
    (prefillCustomerId?: string) => {
      setSelectedCustomerId(prefillCustomerId || customerParam || "");
      setReservationDate(todayDateInput());
      setExpectedDeliveryDate("");
      setAgreedTotal("");
      setNotes("");
      setItems([{ key: `row-${Date.now()}`, productId: "", quantity: 1 }]);
      setCreateOpen(true);
    },
    [customerParam]
  );

  useEffect(() => {
    if (openNewParam) {
      openCreateModal(customerParam);
    }
  }, [openNewParam, customerParam, openCreateModal]);

  const productMap = useMemo(() => {
    const map = new Map<string, ProductResponse>();
    for (const p of products) map.set(p.id, p);
    return map;
  }, [products]);

  const catalogSum = useMemo(() => {
    return items.reduce((acc, row) => {
      const prod = productMap.get(row.productId);
      if (!prod || !row.quantity || row.quantity < 1) return acc;
      return acc + Number(prod.price) * row.quantity;
    }, 0);
  }, [items, productMap]);

  const updateFilter = (nextStatus: string, nextCustomerId: string) => {
    const qs = new URLSearchParams();
    if (nextStatus) qs.set("status", nextStatus);
    if (nextCustomerId) qs.set("customerId", nextCustomerId);
    const str = qs.toString();
    router.replace(str ? `/reservations?${str}` : "/reservations");
  };

  const handleAddItem = () => {
    setItems((prev) => [
      ...prev,
      { key: `row-${Date.now()}-${prev.length}`, productId: "", quantity: 1 },
    ]);
  };

  const handleRemoveItem = (key: string) => {
    setItems((prev) => (prev.length > 1 ? prev.filter((item) => item.key !== key) : prev));
  };

  const handleItemChange = (key: string, patch: Partial<DraftItemRow>) => {
    setItems((prev) => prev.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedCustomerId) {
      toast.error(t.reservations.validationSelectCustomer);
      return;
    }
    const validItems = items.filter((row) => row.productId);
    if (validItems.length === 0) {
      toast.error(t.reservations.validationAddItem);
      return;
    }
    for (const row of validItems) {
      if (!row.quantity || row.quantity < 1) {
        toast.error(t.reservations.validationQuantityPositive);
        return;
      }
    }
    const parsedTotal = Number(agreedTotal);
    if (!Number.isFinite(parsedTotal) || parsedTotal <= 0) {
      toast.error(t.reservations.validationTotalPositive);
      return;
    }

    setSubmitting(true);
    try {
      const created = await reservationsApi.create({
        customerId: selectedCustomerId,
        items: validItems.map((row) => ({
          productId: row.productId,
          quantity: row.quantity,
        })),
        reservationDate: reservationDate
          ? new Date(`${reservationDate}T12:00:00`).toISOString()
          : undefined,
        expectedDeliveryDate: expectedDeliveryDate || null,
        totalAmount: Number(parsedTotal.toFixed(2)),
        notes: notes.trim() || null,
      });
      toast.success(t.reservations.createdToast);
      setCreateOpen(false);
      await loadData();
      router.push(`/reservations/detail?id=${created.id}`);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSubmitting(false);
    }
  };

  const handleDownloadPdf = async (reservation: ReservationResponse) => {
    setDownloadingId(reservation.id);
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
      setDownloadingId(null);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.reservations.title}
        subtitle={t.reservations.subtitle}
        actions={
          <button
            type="button"
            onClick={() => openCreateModal()}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" />
            <span>{t.reservations.newReservation}</span>
          </button>
        }
      />

      {summary && (
        <div className="mb-5 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <KpiCard
            label={t.reservations.summaryActive}
            value={summary.activeReservationsCount}
            hint={`${summary.totalReservationsCount} ${t.reservations.summaryTotal.toLowerCase()}`}
            icon={<BookmarkCheck className="h-5 w-5" />}
            accent="indigo"
          />
          <KpiCard
            label={t.reservations.summaryAgreed}
            value={formatCurrency(summary.totalAgreedAmount)}
            icon={<CheckCircle2 className="h-5 w-5" />}
            accent="slate"
          />
          <KpiCard
            label={t.reservations.summaryReceived}
            value={formatCurrency(summary.totalReceivedAmount)}
            icon={<DollarSign className="h-5 w-5" />}
            accent="emerald"
          />
          <KpiCard
            label={t.reservations.summaryOutstanding}
            value={formatCurrency(summary.totalOutstandingAmount)}
            icon={<Wallet className="h-5 w-5" />}
            accent="amber"
          />
        </div>
      )}

      {/* Filter Bar */}
      <div className="mb-5 flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:flex-row sm:items-center">
        <div className="flex flex-wrap gap-1.5">
          {STATUS_OPTIONS.map((st) => {
            const active = statusParam === st;
            return (
              <button
                key={st || "ALL"}
                type="button"
                onClick={() => updateFilter(st, customerParam)}
                className={`rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                  active
                    ? "bg-indigo-600 text-white"
                    : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                }`}
              >
                {st ? t.enums.reservationStatus[st] : t.reservations.allStatuses}
              </button>
            );
          })}
        </div>

        <select
          value={customerParam}
          onChange={(e) => updateFilter(statusParam, e.target.value)}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700 outline-none focus:border-indigo-500 sm:ml-auto"
        >
          <option value="">{t.nav.allCustomers}</option>
          {customers.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
      </div>

      {loading ? (
        <LoadingSkeleton rows={6} />
      ) : reservations.length === 0 ? (
        <EmptyState
          icon={<BookmarkCheck className="h-7 w-7" />}
          title={t.common.noData}
          action={
            <button
              type="button"
              onClick={() => openCreateModal()}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.reservations.newReservation}</span>
            </button>
          }
        />
      ) : (
        <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50/70 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-5 py-3.5">{t.reservations.customer}</th>
                  <th className="px-4 py-3.5">{t.reservations.reservationDate}</th>
                  <th className="px-4 py-3.5">{t.reservations.expectedDeliveryDate}</th>
                  <th className="px-4 py-3.5">{t.reservations.status}</th>
                  <th className="px-4 py-3.5 text-right">{t.reservations.agreedTotal}</th>
                  <th className="px-4 py-3.5 text-right">{t.reservations.paidAmount}</th>
                  <th className="px-4 py-3.5 text-right">{t.reservations.outstandingBalance}</th>
                  <th className="px-4 py-3.5">{t.reservations.completionPercentage}</th>
                  <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {reservations.map((res) => {
                  const pct = Math.min(100, Math.max(0, Number(res.paymentCompletionPercentage || 0)));
                  return (
                    <tr key={res.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-2.5">
                          <CustomerAvatar
                            customerId={res.customerId}
                            name={res.customerName}
                            photo={res.customerPhoto}
                            updatedAt={res.updatedAt}
                            size="sm"
                          />
                          <div className="min-w-0">
                            <Link
                              href={`/reservations/detail?id=${res.id}`}
                              className="block truncate font-semibold text-slate-900 hover:text-indigo-600"
                            >
                              {res.customerName}
                            </Link>
                            <p className="text-xs text-slate-500">
                              {res.items.map((it) => `${it.quantity}× ${it.productName}`).join(", ")}
                            </p>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-3.5 text-slate-600">
                        {formatDate(res.reservationDate, locale)}
                      </td>
                      <td className="px-4 py-3.5 text-slate-600">
                        {res.expectedDeliveryDate ? formatDate(res.expectedDeliveryDate, locale) : "—"}
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="reservationStatus" value={res.status} />
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-semibold text-slate-900">
                        {formatCurrency(res.totalAmount)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-medium text-emerald-700">
                        {formatCurrency(res.paidAmount)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-medium text-amber-700">
                        {formatCurrency(res.outstandingBalance)}
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="flex items-center gap-2">
                          <div className="h-2 w-20 overflow-hidden rounded-full bg-slate-100">
                            <div
                              className={`h-full rounded-full transition-all ${
                                pct >= 100 ? "bg-emerald-500" : "bg-indigo-500"
                              }`}
                              style={{ width: `${pct}%` }}
                            />
                          </div>
                          <span className="tabular-nums text-xs font-medium text-slate-600">
                            {pct.toFixed(0)}%
                          </span>
                        </div>
                      </td>
                      <td className="px-5 py-3.5 text-right">
                        <div className="flex items-center justify-end gap-1">
                          <button
                            type="button"
                            onClick={() => void handleDownloadPdf(res)}
                            disabled={downloadingId === res.id}
                            title={t.reservations.downloadPdf}
                            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-indigo-600 disabled:opacity-50"
                          >
                            <FileDown className="h-4 w-4" />
                          </button>
                          <Link
                            href={`/reservations/detail?id=${res.id}`}
                            title={t.reservations.viewDetails}
                            className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 text-xs font-semibold text-indigo-600 hover:bg-indigo-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            <span>{t.common.details}</span>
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
      )}

      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title={t.reservations.newReservation}
        subtitle={t.reservations.subtitle}
        size="lg"
        footer={
          <>
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="create-reservation-form"
              disabled={submitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.create}
            </button>
          </>
        }
      >
        <form id="create-reservation-form" onSubmit={(e) => void handleCreateSubmit(e)} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.customer} *
            </label>
            <select
              value={selectedCustomerId}
              onChange={(e) => setSelectedCustomerId(e.target.value)}
              required
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            >
              <option value="">{t.reservations.selectCustomer}</option>
              {customers.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <label className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.itemsTitle} *
              </label>
              <button
                type="button"
                onClick={handleAddItem}
                className="inline-flex items-center gap-1 rounded-lg bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>{t.reservations.addItem}</span>
              </button>
            </div>

            {items.map((row) => {
              const prod = productMap.get(row.productId);
              return (
                <div
                  key={row.key}
                  className="grid grid-cols-1 gap-2 rounded-xl border border-slate-200 bg-slate-50/50 p-3 sm:grid-cols-12 sm:items-center"
                >
                  <div className="sm:col-span-7">
                    <select
                      value={row.productId}
                      onChange={(e) => {
                        const nextId = e.target.value;
                        handleItemChange(row.key, { productId: nextId });
                        if (!agreedTotal && nextId) {
                          const p = productMap.get(nextId);
                          if (p) {
                            const suggested = Number(p.price) * row.quantity;
                            setAgreedTotal(suggested.toFixed(2));
                          }
                        }
                      }}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                    >
                      <option value="">{t.reservations.selectProduct}</option>
                      {products.map((p) => (
                        <option key={p.id} value={p.id} disabled={p.quantity <= 0}>
                          {p.name} ({formatCurrency(p.price)} · {p.quantity} un.)
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="sm:col-span-2">
                    <input
                      type="number"
                      min={1}
                      max={prod ? Math.max(1, prod.quantity) : undefined}
                      value={row.quantity}
                      onChange={(e) =>
                        handleItemChange(row.key, {
                          quantity: Math.max(1, Number.parseInt(e.target.value || "1", 10)),
                        })
                      }
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                    />
                  </div>
                  <div className="flex items-center justify-between gap-2 sm:col-span-3 sm:justify-end">
                    <span className="tabular-nums text-xs font-medium text-slate-600">
                      {prod ? formatCurrency(Number(prod.price) * row.quantity) : "—"}
                    </span>
                    {items.length > 1 && (
                      <button
                        type="button"
                        onClick={() => handleRemoveItem(row.key)}
                        className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-50"
                        aria-label={t.reservations.removeItem}
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.reservationDate} *
              </label>
              <input
                type="date"
                value={reservationDate}
                onChange={(e) => setReservationDate(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.expectedDeliveryDate} ({t.common.optional})
              </label>
              <input
                type="date"
                value={expectedDeliveryDate}
                onChange={(e) => setExpectedDeliveryDate(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.agreedTotal} (R$) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                value={agreedTotal}
                onChange={(e) => setAgreedTotal(e.target.value)}
                placeholder={catalogSum > 0 ? catalogSum.toFixed(2) : "0.00"}
                required
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3.5 py-2 text-xs text-slate-600">
            <span>{t.reservations.agreedTotalHint}</span>
            {catalogSum > 0 && (
              <button
                type="button"
                onClick={() => setAgreedTotal(catalogSum.toFixed(2))}
                className="font-semibold text-indigo-600 hover:underline"
              >
                {t.reservations.catalogTotal}: {formatCurrency(catalogSum)}
              </button>
            )}
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.notes} ({t.common.optional})
            </label>
            <textarea
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>
    </AppShell>
  );
}

export default function ReservationsPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={6} />}>
      <ReservationsContent />
    </Suspense>
  );
}
