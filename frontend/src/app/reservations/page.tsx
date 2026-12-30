"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams, type ReadonlyURLSearchParams } from "next/navigation";
import {
  BookmarkCheck,
  CheckCircle2,
  DollarSign,
  Eye,
  PackagePlus,
  Plus,
  Trash2,
  UserPlus,
  Wallet,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Modal } from "@/components/ui/Modal";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { PdfShareActions } from "@/components/pdf/PdfShareActions";
import { QuickAddCustomerModal } from "@/components/quick-add/QuickAddCustomerModal";
import { QuickAddProductModal } from "@/components/quick-add/QuickAddProductModal";
import { InstallmentScheduleConfigurator } from "@/components/installments/InstallmentScheduleConfigurator";
import { CurrencyInput } from "@/components/ui/CurrencyInput";
import {
  centsToApiNumber,
  decimalToCents,
  formatBrlFromCents,
} from "@/lib/currency";
import { customersApi, productsApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  formatCurrency,
  formatDate,
  formatReferenceNumber,
  isDirectSalleRecord,
  isSalleRecord,
} from "@/lib/format";
import {
  buildSalePaymentSubmissionPayload,
  calculateDownPaymentSummary,
  calculateFlexibleInstallmentSchedule,
  clampPaymentDay,
  extractDayOfMonth,
  getDefaultFirstDueDate,
  resizeFlexibleInstallmentDrafts,
  type FlexibleInstallmentDraft,
  type InstallmentConfigurationMode,
} from "@/lib/installment-schedule";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  PaymentMethod,
  ProductResponse,
  ReservationResponse,
  ReservationStatus,
  ReservationSummaryResponse,
} from "@/types/api";

const PAYMENT_METHODS: PaymentMethod[] = [
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];

function generateClientRequestId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `req-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

const STATUS_OPTIONS: Array<ReservationStatus | ""> = [
  "",
  "PENDING",
  "CONFIRMED",
  "SALLE",
  "CANCELLED",
];

type ViewMode = "" | "reservations" | "salles";

interface DraftItemRow {
  key: string;
  productId: string;
  quantity: number;
  finalUnitPriceCents: number | null;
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
  const viewParam = (searchParams.get("view") as ViewMode | null) || "";
  const customerParam = searchParams.get("customerId") || "";
  const openNewParam = searchParams.get("new") === "1";
  const modeParam = searchParams.get("mode");

  const [reservations, setReservations] = useState<ReservationResponse[]>([]);
  const [summary, setSummary] = useState<ReservationSummaryResponse | null>(null);
  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const requestKey = `${customerParam}:${statusParam}:${viewParam}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;
  const [searchQuery, setSearchQuery] = useState("");
  const [statusUpdatingId, setStatusUpdatingId] = useState<string | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<ReservationResponse | null>(null);
  const [deleting, setDeleting] = useState(false);

  const handleDeleteCancelled = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await reservationsApi.delete(deleteTarget.id);
      toast.success(t.reservations.deletedToast);
      setDeleteTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeleting(false);
    }
  };

  const [createOpen, setCreateOpen] = useState(false);
  const [dismissedParams, setDismissedParams] = useState<ReadonlyURLSearchParams | null>(null);
  const [createModeOverride, setCreateModeOverride] = useState<"reservation" | "salle" | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [selectedCustomerOverride, setSelectedCustomerOverride] = useState<string | null>(null);
  const [reservationDate, setReservationDate] = useState(todayDateInput);
  const [expectedDeliveryDate, setExpectedDeliveryDate] = useState("");
  const [downPaymentCents, setDownPaymentCents] = useState<number | null>(null);
  const [downPaymentDate, setDownPaymentDate] = useState(todayDateInput);
  const [downPaymentMethod, setDownPaymentMethod] = useState<PaymentMethod>("PIX");
  const [createRequestId, setCreateRequestId] = useState<string>(generateClientRequestId);
  const [notes, setNotes] = useState("");
  const [splitInstallments, setSplitInstallments] = useState(false);
  const [installmentMode, setInstallmentMode] =
    useState<InstallmentConfigurationMode>("EQUAL");
  const [installmentCount, setInstallmentCount] = useState("2");
  const [firstDueDate, setFirstDueDate] = useState("");
  const [paymentDay, setPaymentDay] = useState("15");
  const [installmentDrafts, setInstallmentDrafts] = useState<FlexibleInstallmentDraft[]>(() =>
    resizeFlexibleInstallmentDrafts([], 2, "", 15)
  );
  const [items, setItems] = useState<DraftItemRow[]>([
    { key: "row-1", productId: "", quantity: 1, finalUnitPriceCents: null },
  ]);
  const [quickCustomerOpen, setQuickCustomerOpen] = useState(false);
  const [quickProductTargetKey, setQuickProductTargetKey] = useState<string | null>(null);

  const isUrlCreateOpen = openNewParam && dismissedParams !== searchParams;
  const isCreateModalOpen = createOpen || isUrlCreateOpen;
  const createMode: "reservation" | "salle" =
    createModeOverride ?? (isUrlCreateOpen && modeParam === "salle" ? "salle" : "reservation");
  const selectedCustomerId = selectedCustomerOverride ?? customerParam;

  const fetchData = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const [listRes, sumRes, custRes, prodRes] = await Promise.all([
          reservationsApi.list({
            customerId: customerParam || undefined,
            status: statusParam || undefined,
            view: !statusParam && viewParam ? viewParam : undefined,
          }),
          reservationsApi.summary(),
          customersApi.list(),
          productsApi.list(),
        ]);
        if (!isActive()) return;
        setReservations(listRes);
        setSummary(sumRes);
        setCustomers(custRes);
        setProducts(prodRes);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [customerParam, requestKey, statusParam, viewParam, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const [listRes, sumRes, custRes, prodRes] = await Promise.all([
          reservationsApi.list({
            customerId: customerParam || undefined,
            status: statusParam || undefined,
            view: !statusParam && viewParam ? viewParam : undefined,
          }),
          reservationsApi.summary(),
          customersApi.list(),
          productsApi.list(),
        ]);
        if (!active) return;
        setReservations(listRes);
        setSummary(sumRes);
        setCustomers(custRes);
        setProducts(prodRes);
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
  }, [customerParam, requestKey, statusParam, viewParam, toast, t.common.unexpectedError]);

  const loadData = useCallback(async () => {
    setReloading(true);
    try {
      await fetchData();
    } finally {
      setReloading(false);
    }
  }, [fetchData]);

  const resetCreateForm = () => {
    setCreateModeOverride(null);
    setSelectedCustomerOverride(null);
    setReservationDate(todayDateInput());
    setExpectedDeliveryDate("");
    setDownPaymentCents(null);
    setDownPaymentDate(todayDateInput());
    setDownPaymentMethod("PIX");
    setCreateRequestId(generateClientRequestId());
    setNotes("");
    setSplitInstallments(false);
    setInstallmentMode("EQUAL");
    setInstallmentCount("2");
    setFirstDueDate("");
    setPaymentDay("15");
    setInstallmentDrafts(resizeFlexibleInstallmentDrafts([], 2, "", 15));
    setItems([{ key: "row-1", productId: "", quantity: 1, finalUnitPriceCents: null }]);
  };

  const openCreateModal = (
    prefillCustomerId?: string,
    mode: "reservation" | "salle" = "reservation"
  ) => {
    resetCreateForm();
    setCreateModeOverride(mode);
    setSelectedCustomerOverride(prefillCustomerId ?? customerParam ?? "");
    setCreateOpen(true);
  };

  const closeCreateModal = () => {
    setCreateOpen(false);
    setDismissedParams(searchParams);
    resetCreateForm();
  };

  const customerMap = useMemo(() => {
    const map = new Map<string, CustomerResponse>();
    for (const c of customers) map.set(c.id, c);
    return map;
  }, [customers]);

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

  const agreedTotalCents = useMemo(() => {
    return items.reduce((acc, row) => {
      if (!row.productId || !row.quantity || row.quantity < 1) return acc;
      if (row.finalUnitPriceCents === null || row.finalUnitPriceCents < 0) return acc;
      return acc + row.finalUnitPriceCents * row.quantity;
    }, 0);
  }, [items]);

  const downPaymentSummary = useMemo(() => {
    const totalNum = agreedTotalCents > 0 ? centsToApiNumber(agreedTotalCents) : 0;
    const dpNum =
      downPaymentCents !== null ? centsToApiNumber(downPaymentCents) : 0;
    return calculateDownPaymentSummary({
      totalSaleAmount: totalNum,
      downPaymentAmount: dpNum,
      downPaymentMethod,
    });
  }, [agreedTotalCents, downPaymentCents, downPaymentMethod]);

  const schedulePreviewCalc = useMemo(() => {
    const cnt = Math.max(1, Math.min(120, Number.parseInt(installmentCount || "1", 10) || 1));
    return calculateFlexibleInstallmentSchedule({
      mode: installmentMode,
      totalAmount: downPaymentSummary.remainingBalance,
      installmentCount: installmentMode === "EQUAL" ? cnt : installmentDrafts.length || cnt,
      drafts: installmentDrafts,
      firstDueDate,
      paymentDay: clampPaymentDay(Number(paymentDay) || 15),
      finalInstallmentRounding: downPaymentSummary.hasDownPayment,
    });
  }, [
    downPaymentSummary.remainingBalance,
    downPaymentSummary.hasDownPayment,
    installmentMode,
    installmentCount,
    installmentDrafts,
    firstDueDate,
    paymentDay,
  ]);

  const updateFilter = (nextStatus: string, nextCustomerId: string, nextView: ViewMode = "") => {
    const qs = new URLSearchParams();
    if (nextView && !nextStatus) qs.set("view", nextView);
    if (nextStatus) qs.set("status", nextStatus);
    if (nextCustomerId) qs.set("customerId", nextCustomerId);
    const str = qs.toString();
    router.replace(str ? `/reservations?${str}` : "/reservations");
  };

  const handleQuickConvertToSalle = async (res: ReservationResponse) => {
    setStatusUpdatingId(res.id);
    try {
      await reservationsApi.updateStatus(res.id, { status: "SALLE" });
      toast.success(t.reservations.convertedToSalleToast);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setStatusUpdatingId(null);
    }
  };

  const filteredReservations = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return reservations;
    return reservations.filter((r) => {
      const ref = formatReferenceNumber(r.reservationNumber, r.id).toLowerCase();
      return (
        r.customerName.toLowerCase().includes(q) ||
        ref.includes(q) ||
        r.items.some((it) => it.productName.toLowerCase().includes(q))
      );
    });
  }, [reservations, searchQuery]);

  const handleAddItem = () => {
    setItems((prev) => [
      ...prev,
      {
        key: `row-${Date.now()}-${prev.length}`,
        productId: "",
        quantity: 1,
        finalUnitPriceCents: null,
      },
    ]);
  };

  const handleRemoveItem = (key: string) => {
    setItems((prev) => (prev.length > 1 ? prev.filter((item) => item.key !== key) : prev));
  };

  const handleItemChange = (key: string, patch: Partial<DraftItemRow>) => {
    setItems((prev) => prev.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  };

  const handleCustomerQuickCreated = async (created: CustomerResponse) => {
    setCustomers((prev) => (prev.some((c) => c.id === created.id) ? prev : [...prev, created]));
    setSelectedCustomerOverride(created.id);
    try {
      const refreshed = await customersApi.list();
      setCustomers(
        refreshed.some((c) => c.id === created.id) ? refreshed : [...refreshed, created]
      );
    } catch {
      // Keep optimistic list with newly created customer
    }
  };

  const handleProductQuickCreated = async (created: ProductResponse) => {
    const targetKey = quickProductTargetKey;
    setProducts((prev) => (prev.some((p) => p.id === created.id) ? prev : [...prev, created]));

    const createdPriceCents = decimalToCents(created.price);
    setItems((prev) => {
      if (targetKey && targetKey !== "__new__" && prev.some((r) => r.key === targetKey)) {
        return prev.map((r) =>
          r.key === targetKey
            ? { ...r, productId: created.id, finalUnitPriceCents: createdPriceCents }
            : r
        );
      }
      const emptyRow = prev.find((r) => !r.productId);
      if (emptyRow) {
        return prev.map((r) =>
          r.key === emptyRow.key
            ? { ...r, productId: created.id, finalUnitPriceCents: createdPriceCents }
            : r
        );
      }
      return [
        ...prev,
        {
          key: `row-${Date.now()}-${prev.length}`,
          productId: created.id,
          quantity: 1,
          finalUnitPriceCents: createdPriceCents,
        },
      ];
    });

    try {
      const refreshed = await productsApi.list();
      setProducts(
        refreshed.some((p) => p.id === created.id) ? refreshed : [...refreshed, created]
      );
    } catch {
      // Keep optimistic list with newly created product
    }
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
      if (row.finalUnitPriceCents === null || row.finalUnitPriceCents < 0) {
        toast.error(t.reservations.validationItemFinalPriceRequired);
        return;
      }
    }
    if (agreedTotalCents <= 0) {
      toast.error(t.reservations.validationTotalPositive);
      return;
    }
    const parsedTotal = centsToApiNumber(agreedTotalCents);
    const parsedDownPayment =
      downPaymentCents !== null ? centsToApiNumber(downPaymentCents) : 0;

    if (!downPaymentSummary.valid) {
      if (downPaymentSummary.error === "NEGATIVE_DOWN_PAYMENT") {
        toast.error(t.reservations.downPaymentNegativeError);
      } else if (downPaymentSummary.error === "EXCEEDS_SALE_TOTAL") {
        toast.error(t.reservations.downPaymentExceedsTotalError);
      } else if (downPaymentSummary.error === "MISSING_PAYMENT_METHOD") {
        toast.error(t.reservations.downPaymentMethodRequiredError);
      }
      return;
    }

    const shouldSplit =
      splitInstallments &&
      !downPaymentSummary.isFullyPaidUpfront &&
      downPaymentSummary.remainingBalance > 0;
    if (shouldSplit) {
      if (!schedulePreviewCalc.valid) {
        toast.error(t.reservations.scheduleValidationBlockedToast);
        return;
      }
      const cnt =
        installmentMode === "EQUAL"
          ? Number(installmentCount)
          : schedulePreviewCalc.installments.length;
      if (!Number.isInteger(cnt) || cnt < 1) {
        toast.error(t.common.unexpectedError);
        return;
      }
    }

    const paymentPayload = buildSalePaymentSubmissionPayload({
      totalSaleAmount: parsedTotal,
      downPaymentAmount: parsedDownPayment,
      downPaymentMethod,
      downPaymentDate: downPaymentDate
        ? new Date(`${downPaymentDate}T12:00:00`).toISOString()
        : "",
      clientRequestId: createRequestId,
      splitInstallments: shouldSplit,
      mode: installmentMode,
      installmentCount:
        installmentMode === "EQUAL"
          ? Number(installmentCount)
          : schedulePreviewCalc.installments.length,
      firstDueDate,
      paymentDay: Number(paymentDay),
      calculatedInstallments: schedulePreviewCalc.installments,
    });

    setSubmitting(true);
    try {
      const created = await reservationsApi.create({
        customerId: selectedCustomerId,
        items: validItems.map((row) => ({
          productId: row.productId,
          quantity: row.quantity,
          finalUnitPrice: Number(centsToApiNumber(row.finalUnitPriceCents ?? 0).toFixed(2)),
        })),
        reservationDate: reservationDate
          ? new Date(`${reservationDate}T12:00:00`).toISOString()
          : undefined,
        expectedDeliveryDate: expectedDeliveryDate || null,
        totalAmount: Number(parsedTotal.toFixed(2)),
        notes: notes.trim() || null,
        installmentCount: paymentPayload.installmentCount,
        firstDueDate: paymentPayload.firstDueDate,
        paymentDay: paymentPayload.paymentDay,
        initialStatus: createMode === "salle" ? "SALLE" : "PENDING",
        installmentConfigurationMode: paymentPayload.installmentConfigurationMode,
        installments: paymentPayload.installments,
        downPaymentAmount: paymentPayload.downPaymentAmount,
        downPaymentMethod: paymentPayload.downPaymentMethod as PaymentMethod | null,
        downPaymentDate: paymentPayload.downPaymentDate,
        clientRequestId: paymentPayload.clientRequestId,
      });
      toast.success(
        createMode === "salle" ? t.reservations.salleCreatedToast : t.reservations.createdToast
      );
      closeCreateModal();
      router.push(`/reservations/detail?id=${created.id}`);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.reservations.title}
        subtitle={t.reservations.subtitle}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => openCreateModal(undefined, "reservation")}
              className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-white px-4 py-2.5 text-sm font-semibold text-indigo-700 shadow-xs hover:bg-indigo-50"
            >
              <Plus className="h-4 w-4" />
              <span>{t.reservations.newReservation}</span>
            </button>
            <button
              type="button"
              onClick={() => openCreateModal(undefined, "salle")}
              className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs hover:bg-violet-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.reservations.newSalle}</span>
            </button>
          </div>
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

      {/* View Tabs (Reservations vs Salles over the same entity) */}
      <div className="mb-3 flex flex-wrap gap-2">
        {(
          [
            { id: "", label: t.reservations.viewAll },
            { id: "reservations", label: t.reservations.viewReservations },
            { id: "salles", label: t.reservations.viewSalles },
          ] as Array<{ id: ViewMode; label: string }>
        ).map((tab) => {
          const active = !statusParam && viewParam === tab.id;
          return (
            <button
              key={tab.id || "ALL_VIEW"}
              type="button"
              onClick={() => updateFilter("", customerParam, tab.id)}
              className={`rounded-xl px-4 py-2 text-xs font-bold transition ${
                active
                  ? "bg-slate-900 text-white shadow-xs"
                  : "border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
              }`}
            >
              {tab.label}
            </button>
          );
        })}
      </div>

      {/* Filter Bar */}
      <div className="mb-5 flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:flex-row sm:items-center">
        <div className="flex flex-wrap gap-1.5">
          {STATUS_OPTIONS.map((st) => {
            const active = statusParam === st && (st !== "" || !viewParam);
            return (
              <button
                key={st || "ALL"}
                type="button"
                onClick={() => updateFilter(st, customerParam, "")}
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

        <input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder={t.common.search}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-indigo-500 sm:ml-auto sm:w-48"
        />

        <select
          value={customerParam}
          onChange={(e) => updateFilter(statusParam, e.target.value, viewParam)}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700 outline-none focus:border-indigo-500"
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
      ) : filteredReservations.length === 0 ? (
        <EmptyState
          icon={<BookmarkCheck className="h-7 w-7" />}
          title={t.common.noData}
          action={
            <div className="flex flex-wrap items-center justify-center gap-2">
              <button
                type="button"
                onClick={() => openCreateModal(undefined, "reservation")}
                className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
              >
                <Plus className="h-4 w-4" />
                <span>{t.reservations.newReservation}</span>
              </button>
              <button
                type="button"
                onClick={() => openCreateModal(undefined, "salle")}
                className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2 text-sm font-semibold text-white hover:bg-violet-700"
              >
                <Plus className="h-4 w-4" />
                <span>{t.reservations.newSalle}</span>
              </button>
            </div>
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
                {filteredReservations.map((res) => {
                  const pct = Math.min(100, Math.max(0, Number(res.paymentCompletionPercentage || 0)));
                  const rowIsSalle = isSalleRecord(res);
                  const rowIsDirectSalle = isDirectSalleRecord(res);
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
                              <span className="mr-1.5 font-bold text-indigo-700">
                                {formatReferenceNumber(res.reservationNumber, res.id)}
                              </span>
                              {res.customerName}
                            </Link>
                            <p className="text-xs text-slate-500">
                              {res.items.map((it) => `${it.quantity}× ${it.productName}`).join(", ")}
                              {res.installments && res.installments.length > 0
                                ? ` · ${res.installments.length} ${t.reservations.installmentsTitle}`
                                : ""}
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
                        <div className="flex flex-col items-start gap-1">
                          <EnumBadge category="reservationStatus" value={res.status} />
                          {rowIsDirectSalle && (
                            <span className="inline-flex items-center rounded-md bg-violet-50 px-2 py-0.5 text-[10px] font-semibold text-violet-700 ring-1 ring-inset ring-violet-200">
                              {t.reservations.directSalleBadge}
                            </span>
                          )}
                          {res.financialStatus && (
                            <EnumBadge
                              category="reservationFinancialStatus"
                              value={res.financialStatus}
                            />
                          )}
                        </div>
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
                          {(res.status === "PENDING" || res.status === "CONFIRMED") && (
                            <button
                              type="button"
                              disabled={statusUpdatingId === res.id}
                              onClick={() => handleQuickConvertToSalle(res)}
                              className="inline-flex items-center gap-1 rounded-lg bg-violet-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-violet-700 disabled:opacity-60"
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" />
                              <span>{t.reservations.convertToSalle}</span>
                            </button>
                          )}
                          <PdfShareActions
                            compact
                            customerPhone={customerMap.get(res.customerId)?.whatsapp}
                            documentTitle={t.reservations.downloadPdf}
                            defaultFileName={
                              res.saleName?.trim()
                                ? `${res.saleName.trim().replace(/\.pdf$/i, "")}.pdf`
                                : `${res.customerName || "Cliente"} - ${(res.items ?? []).map((i) => i.productName).filter(Boolean).join(", ") || "Produto"} - ${new Date().toLocaleDateString("pt-BR").replace(/\//g, "-")}.pdf`
                            }
                            fetchPdf={() => reservationsApi.downloadPdf(res.id)}
                            onSavedToast={
                              rowIsSalle
                                ? t.reservations.sallePdfDownloaded
                                : t.reservations.pdfDownloadedToast
                            }
                            onErrorToast={t.reservations.pdfDownloadError}
                          />
                          <Link
                            href={`/reservations/detail?id=${res.id}`}
                            title={t.reservations.viewDetails}
                            className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 text-xs font-semibold text-indigo-600 hover:bg-indigo-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            <span>{t.common.details}</span>
                          </Link>
                          {res.status === "CANCELLED" && (
                            <button
                              type="button"
                              onClick={() => setDeleteTarget(res)}
                              title={t.reservations.deleteOperation}
                              className="inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-semibold text-rose-600 hover:bg-rose-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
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
        open={isCreateModalOpen}
        onClose={closeCreateModal}
        title={
          createMode === "salle"
            ? t.reservations.createSalleTitle
            : t.reservations.newReservation
        }
        subtitle={
          createMode === "salle"
            ? t.reservations.directSalleNoReservationNote
            : t.reservations.subtitle
        }
        size="lg"
        footer={
          <>
            <button
              type="button"
              onClick={closeCreateModal}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="create-reservation-form"
              disabled={
                submitting ||
                !downPaymentSummary.valid ||
                (splitInstallments &&
                  !downPaymentSummary.isFullyPaidUpfront &&
                  downPaymentSummary.remainingBalance > 0 &&
                  !schedulePreviewCalc.valid)
              }
              className={`rounded-lg px-4 py-2 text-sm font-semibold text-white disabled:opacity-50 ${
                createMode === "salle"
                  ? "bg-violet-600 hover:bg-violet-700"
                  : "bg-indigo-600 hover:bg-indigo-700"
              }`}
            >
              {submitting
                ? t.common.saving
                : createMode === "salle"
                  ? t.reservations.createSalleAction
                  : t.common.create}
            </button>
          </>
        }
      >
        <form id="create-reservation-form" onSubmit={(e) => void handleCreateSubmit(e)} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.createModeLabel}
            </label>
            <div className="grid grid-cols-2 gap-2 rounded-xl border border-slate-200 bg-slate-50 p-1">
              <button
                type="button"
                onClick={() => setCreateModeOverride("reservation")}
                className={`rounded-lg px-3 py-2 text-xs font-semibold transition ${
                  createMode === "reservation"
                    ? "bg-indigo-600 text-white shadow-xs"
                    : "text-slate-600 hover:bg-white"
                }`}
              >
                {t.reservations.createModeReservation}
              </button>
              <button
                type="button"
                onClick={() => setCreateModeOverride("salle")}
                className={`rounded-lg px-3 py-2 text-xs font-semibold transition ${
                  createMode === "salle"
                    ? "bg-violet-600 text-white shadow-xs"
                    : "text-slate-600 hover:bg-white"
                }`}
              >
                {t.reservations.createModeSalle}
              </button>
            </div>
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.customer} *
            </label>
            <div className="flex items-center gap-2">
              <select
                value={selectedCustomerId}
                onChange={(e) => setSelectedCustomerOverride(e.target.value)}
                required
                className="min-w-0 flex-1 rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                <option value="">{t.reservations.selectCustomer}</option>
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
              <button
                type="button"
                onClick={() => setQuickCustomerOpen(true)}
                title={t.quickAdd.addCustomerTooltip}
                aria-label={t.quickAdd.addCustomer}
                className="inline-flex shrink-0 items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-2.5 text-xs font-semibold text-indigo-700 transition hover:bg-indigo-100"
              >
                <UserPlus className="h-4 w-4" />
                <span className="hidden sm:inline">{t.quickAdd.addCustomer}</span>
              </button>
            </div>
          </div>

          <div className="space-y-2.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <label className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.itemsTitle} *
              </label>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setQuickProductTargetKey("__new__")}
                  title={t.quickAdd.addProductTooltip}
                  className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-white px-2.5 py-1 text-xs font-semibold text-indigo-700 transition hover:bg-indigo-50"
                >
                  <PackagePlus className="h-3.5 w-3.5" />
                  <span>{t.quickAdd.addProduct}</span>
                </button>
                <button
                  type="button"
                  onClick={handleAddItem}
                  className="inline-flex items-center gap-1 rounded-lg bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                >
                  <Plus className="h-3.5 w-3.5" />
                  <span>{t.reservations.addItem}</span>
                </button>
              </div>
            </div>

            {items.map((row) => {
              const prod = productMap.get(row.productId);
              const rowFinalTotalCents =
                row.finalUnitPriceCents !== null && row.finalUnitPriceCents >= 0
                  ? row.finalUnitPriceCents * row.quantity
                  : null;
              return (
                <div
                  key={row.key}
                  className="grid grid-cols-1 gap-2 rounded-xl border border-slate-200 bg-slate-50/50 p-3 sm:grid-cols-12 sm:items-start"
                >
                  <div className="space-y-1 sm:col-span-5">
                    <div className="flex items-center gap-1.5">
                      <select
                        value={row.productId}
                        onChange={(e) => {
                          const nextId = e.target.value;
                          const p = productMap.get(nextId);
                          handleItemChange(row.key, {
                            productId: nextId,
                            finalUnitPriceCents: p ? decimalToCents(p.price) : null,
                          });
                        }}
                        className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                      >
                        <option value="">{t.reservations.selectProduct}</option>
                        {products.map((p) => (
                          <option key={p.id} value={p.id} disabled={p.quantity <= 0}>
                            {p.name} ({formatCurrency(p.price)} · {p.quantity} un.)
                          </option>
                        ))}
                      </select>
                      <button
                        type="button"
                        onClick={() => setQuickProductTargetKey(row.key)}
                        title={t.quickAdd.addProductTooltip}
                        aria-label={t.quickAdd.addProduct}
                        className="inline-flex h-[38px] w-[38px] shrink-0 items-center justify-center rounded-lg border border-indigo-200 bg-indigo-50 text-indigo-700 transition hover:bg-indigo-100"
                      >
                        <Plus className="h-4 w-4" />
                      </button>
                    </div>
                    {prod && (
                      <p className="text-[11px] text-slate-500">
                        {t.reservations.referenceUnitPrice}:{" "}
                        <span className="tabular-nums font-medium">{formatCurrency(prod.price)}</span>
                      </p>
                    )}
                  </div>
                  <div className="sm:col-span-2">
                    <label className="mb-1 block text-[10px] font-semibold uppercase tracking-wider text-slate-500 sm:hidden">
                      {t.reservations.quantity}
                    </label>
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
                      aria-label={t.reservations.quantity}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                    />
                  </div>
                  <div className="sm:col-span-3">
                    <label className="mb-1 block text-[10px] font-semibold uppercase tracking-wider text-slate-500 sm:hidden">
                      {t.reservations.finalUnitPrice}
                    </label>
                    <CurrencyInput
                      valueCents={row.finalUnitPriceCents}
                      onChangeCents={(cents) =>
                        handleItemChange(row.key, { finalUnitPriceCents: cents })
                      }
                      placeholder={t.reservations.finalUnitPrice}
                      required={Boolean(row.productId)}
                      disabled={!row.productId}
                      aria-label={t.reservations.finalUnitPrice}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500 disabled:bg-slate-100 disabled:text-slate-400"
                    />
                  </div>
                  <div className="flex items-center justify-between gap-1.5 pt-2 sm:col-span-2 sm:justify-end">
                    <span className="tabular-nums text-xs font-bold text-slate-900">
                      {rowFinalTotalCents !== null ? formatBrlFromCents(rowFinalTotalCents) : "—"}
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
                {createMode === "salle"
                  ? t.reservations.salleDate
                  : t.reservations.reservationDate}{" "}
                *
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
                {t.reservations.agreedTotal}
              </label>
              <div className="flex h-[42px] w-full items-center rounded-xl border border-slate-200 bg-slate-100 px-3 py-2.5 text-sm font-bold text-slate-900 tabular-nums">
                {formatBrlFromCents(agreedTotalCents)}
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3.5 py-2 text-xs text-slate-600">
            <span>{t.reservations.referencePriceHint}</span>
            {catalogSum > 0 && (
              <span className="font-medium text-slate-500 tabular-nums">
                {t.reservations.catalogTotal}: {formatCurrency(catalogSum)}
              </span>
            )}
          </div>

          {/* Payment Configuration: Down Payment + Remaining Balance Installments */}
          <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-4">
            <h3 className="text-xs font-bold uppercase tracking-wider text-slate-700">
              {t.reservations.paymentConfigurationTitle}
            </h3>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <div>
                <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                  {t.reservations.downPaymentAmount} ({t.common.optional})
                </label>
                <CurrencyInput
                  valueCents={downPaymentCents}
                  onChangeCents={setDownPaymentCents}
                  placeholder="R$ 0,00"
                  className={`w-full rounded-xl border bg-white px-3 py-2 text-sm font-semibold text-slate-900 outline-none ${
                    !downPaymentSummary.valid &&
                    (downPaymentSummary.error === "EXCEEDS_SALE_TOTAL" ||
                      downPaymentSummary.error === "NEGATIVE_DOWN_PAYMENT")
                      ? "border-rose-400 focus:border-rose-600"
                      : "border-slate-300 focus:border-indigo-500"
                  }`}
                />
              </div>

              <div>
                <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                  {t.reservations.downPaymentDate}
                </label>
                <input
                  type="date"
                  value={downPaymentDate}
                  onChange={(e) => setDownPaymentDate(e.target.value)}
                  className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                />
              </div>

              <div>
                <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                  {t.reservations.downPaymentMethod}
                </label>
                <select
                  value={downPaymentMethod}
                  onChange={(e) => setDownPaymentMethod(e.target.value as PaymentMethod)}
                  className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                >
                  {PAYMENT_METHODS.map((pm) => (
                    <option key={pm} value={pm}>
                      {t.enums.paymentMethod[pm]}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {!downPaymentSummary.valid &&
              downPaymentSummary.error === "EXCEEDS_SALE_TOTAL" && (
                <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
                  {t.reservations.downPaymentExceedsTotalError}
                </p>
              )}
            {!downPaymentSummary.valid &&
              downPaymentSummary.error === "NEGATIVE_DOWN_PAYMENT" && (
                <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
                  {t.reservations.downPaymentNegativeError}
                </p>
              )}

            <div className="grid grid-cols-1 gap-2.5 text-xs sm:grid-cols-3">
              <div className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2">
                <p className="text-[11px] text-slate-500">{t.reservations.summarySaleTotal}</p>
                <p className="tabular-nums mt-0.5 text-sm font-bold text-slate-900">
                  {formatCurrency(downPaymentSummary.totalSaleAmount)}
                </p>
              </div>
              <div className="rounded-lg border border-emerald-200 bg-emerald-50/70 px-3 py-2">
                <p className="text-[11px] text-emerald-800">{t.reservations.downPaymentAmount}</p>
                <p className="tabular-nums mt-0.5 text-sm font-bold text-emerald-900">
                  {formatCurrency(downPaymentSummary.downPaymentAmount)}
                </p>
              </div>
              <div className="rounded-lg border border-indigo-200 bg-indigo-50/70 px-3 py-2">
                <p className="text-[11px] text-indigo-800">
                  {t.reservations.remainingBalanceLabel}
                </p>
                <p className="tabular-nums mt-0.5 text-sm font-bold text-indigo-900">
                  {formatCurrency(downPaymentSummary.remainingBalance)}
                </p>
              </div>
            </div>

            {downPaymentSummary.isFullyPaidUpfront ? (
              <div className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3.5 py-2.5 text-xs font-medium text-emerald-900">
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                <span>{t.reservations.downPaymentFullyPaidNotice}</span>
              </div>
            ) : (
              <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3.5 space-y-3">
                <label className="flex items-center gap-2 text-xs font-semibold text-slate-800 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={splitInstallments}
                    onChange={(e) => {
                      const checked = e.target.checked;
                      setSplitInstallments(checked);
                      if (checked) {
                        const effectiveFirstDate = firstDueDate || getDefaultFirstDueDate();
                        const effectiveDay = firstDueDate
                          ? clampPaymentDay(Number(paymentDay) || 15)
                          : (extractDayOfMonth(effectiveFirstDate) ?? 15);
                        if (!firstDueDate) {
                          setFirstDueDate(effectiveFirstDate);
                          setPaymentDay(String(effectiveDay));
                        }
                        if (installmentDrafts.length === 0) {
                          const cnt = Math.max(1, Number.parseInt(installmentCount || "2", 10) || 2);
                          setInstallmentDrafts(
                            resizeFlexibleInstallmentDrafts(
                              [],
                              cnt,
                              effectiveFirstDate,
                              effectiveDay
                            )
                          );
                        }
                      }
                    }}
                    className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                  />
                  <span>
                    {downPaymentSummary.hasDownPayment
                      ? t.reservations.splitRemainingBalance
                      : t.reservations.splitIntoInstallments}
                  </span>
                </label>
                <p className="text-xs text-slate-500">{t.reservations.installmentsOptionalHint}</p>

                {splitInstallments && (
                  <div className="pt-1">
                    <InstallmentScheduleConfigurator
                      totalAmount={downPaymentSummary.remainingBalance}
                      mode={installmentMode}
                      onModeChange={setInstallmentMode}
                      installmentCount={installmentCount}
                      onInstallmentCountChange={setInstallmentCount}
                      firstDueDate={firstDueDate}
                      onFirstDueDateChange={setFirstDueDate}
                      paymentDay={paymentDay}
                      onPaymentDayChange={setPaymentDay}
                      drafts={installmentDrafts}
                      onDraftsChange={setInstallmentDrafts}
                      calculation={schedulePreviewCalc}
                      finalInstallmentRounding={downPaymentSummary.hasDownPayment}
                    />
                  </div>
                )}
              </div>
            )}

            {/* Clear Pre-Confirmation Summary */}
            {downPaymentSummary.totalSaleAmount > 0 && (
              <div className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs space-y-1.5">
                <p className="font-bold uppercase tracking-wider text-slate-600">
                  {t.reservations.saleConfirmationSummaryTitle}
                </p>
                <div className="flex items-center justify-between text-slate-700">
                  <span>{t.reservations.summarySaleTotal}</span>
                  <span className="tabular-nums font-semibold">
                    {formatCurrency(downPaymentSummary.totalSaleAmount)}
                  </span>
                </div>
                {downPaymentSummary.hasDownPayment && (
                  <div className="flex items-center justify-between text-emerald-800">
                    <span>
                      {t.reservations.downPaymentBadge} (
                      {t.enums.paymentMethod[downPaymentMethod]}
                      {downPaymentDate ? ` · ${formatDate(downPaymentDate, locale)}` : ""})
                    </span>
                    <span className="tabular-nums font-semibold">
                      {formatCurrency(downPaymentSummary.downPaymentAmount)}
                    </span>
                  </div>
                )}
                <div className="flex items-center justify-between text-indigo-800">
                  <span>
                    {t.reservations.remainingBalanceLabel}
                    {splitInstallments &&
                    !downPaymentSummary.isFullyPaidUpfront &&
                    schedulePreviewCalc.installments.length > 0
                      ? ` (${schedulePreviewCalc.installments.length}x)`
                      : ""}
                  </span>
                  <span className="tabular-nums font-bold">
                    {formatCurrency(downPaymentSummary.remainingBalance)}
                  </span>
                </div>
              </div>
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

      <QuickAddCustomerModal
        open={quickCustomerOpen}
        onClose={() => setQuickCustomerOpen(false)}
        onCreated={(created) => void handleCustomerQuickCreated(created)}
      />

      <QuickAddProductModal
        open={quickProductTargetKey !== null}
        onClose={() => setQuickProductTargetKey(null)}
        onCreated={(created) => void handleProductQuickCreated(created)}
      />

      <ConfirmDialog
        open={deleteTarget !== null}
        onClose={() => setDeleteTarget(null)}
        onConfirm={handleDeleteCancelled}
        title={t.reservations.deleteTitle}
        message={t.reservations.deleteMessage}
        confirmLabel={t.reservations.deleteOperation}
        variant="danger"
        loading={deleting}
      />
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
