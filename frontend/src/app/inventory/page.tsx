"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useRouter, useSearchParams, type ReadonlyURLSearchParams } from "next/navigation";
import { Boxes, Plus } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { EnumBadge, StatusBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { dashboardApi, inventoryApi, productsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency, formatDateTime } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  InventoryReportResponse,
  ProductResponse,
  StockMovementResponse,
  StockMovementType,
} from "@/types/api";

const ALL_TYPES: StockMovementType[] = [
  "SALE",
  "PURCHASE",
  "ADJUSTMENT",
  "RETURN",
  "CANCELLATION",
];
const MANUAL_TYPES: StockMovementType[] = ["PURCHASE", "RETURN", "ADJUSTMENT"];

function InventoryContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const searchKey = searchParams.toString();
  const urlTab: "movements" | "report" =
    searchParams.get("tab") === "report" ? "report" : "movements";
  const [tabOverride, setTabOverride] = useState<{
    searchKey: string;
    tab: "movements" | "report";
  } | null>(null);
  const tab = tabOverride?.searchKey === searchKey ? tabOverride.tab : urlTab;
  const setTab = (next: "movements" | "report") =>
    setTabOverride({ searchKey, tab: next });
  const [filterProductId, setFilterProductId] = useState("");
  const [filterType, setFilterType] = useState<StockMovementType | "">("");
  const [threshold, setThreshold] = useState(5);

  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [movements, setMovements] = useState<StockMovementResponse[]>([]);
  const [report, setReport] = useState<InventoryReportResponse | null>(null);
  const requestKey = `${filterProductId}:${filterType}:${threshold}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const loading = reloading || loadedKey !== requestKey;

  const [modalOpen, setModalOpen] = useState(false);
  const [dismissedParams, setDismissedParams] = useState<ReadonlyURLSearchParams | null>(null);
  const [productId, setProductId] = useState("");
  const [movementType, setMovementType] = useState<StockMovementType>("PURCHASE");
  const [quantityChange, setQuantityChange] = useState("1");
  const [reason, setReason] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const isUrlCreateOpen =
    searchParams.get("action") === "new" &&
    products.length > 0 &&
    dismissedParams !== searchParams;
  const isModalOpen = modalOpen || isUrlCreateOpen;
  const effectiveProductId = productId || products[0]?.id || "";

  const fetchData = useCallback(
    async (isActive: () => boolean = () => true) => {
      try {
        const [prods, movs, rep] = await Promise.all([
          productsApi.list(),
          inventoryApi.listMovements({
            productId: filterProductId || undefined,
            movementType: filterType || undefined,
          }),
          dashboardApi.inventoryReport(threshold),
        ]);
        if (!isActive()) return;
        setProducts(prods);
        setMovements(movs);
        setReport(rep);
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(requestKey);
        }
      }
    },
    [filterProductId, filterType, requestKey, threshold, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const [prods, movs, rep] = await Promise.all([
          productsApi.list(),
          inventoryApi.listMovements({
            productId: filterProductId || undefined,
            movementType: filterType || undefined,
          }),
          dashboardApi.inventoryReport(threshold),
        ]);
        if (!active) return;
        setProducts(prods);
        setMovements(movs);
        setReport(rep);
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
  }, [filterProductId, filterType, requestKey, threshold, toast, t.common.unexpectedError]);

  const loadData = useCallback(async () => {
    setReloading(true);
    try {
      await fetchData();
    } finally {
      setReloading(false);
    }
  }, [fetchData]);

  const productMap = useMemo(() => {
    const map = new Map<string, ProductResponse>();
    for (const p of products) map.set(p.id, p);
    return map;
  }, [products]);

  const resetModalFields = () => {
    setProductId("");
    setMovementType("PURCHASE");
    setQuantityChange("1");
    setReason("");
    setFieldErrors({});
  };

  const openModal = () => {
    resetModalFields();
    setProductId(products[0]?.id || "");
    setModalOpen(true);
  };

  const closeModal = () => {
    setModalOpen(false);
    setDismissedParams(searchParams);
    resetModalFields();
    if (searchParams.get("action") === "new") {
      router.replace("/inventory");
    }
  };

  const handleRecord = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setFieldErrors({});
    try {
      await inventoryApi.recordMovement({
        productId: effectiveProductId,
        movementType,
        quantityChange: Number(quantityChange),
        reason: reason.trim() || null,
      });
      toast.success(t.inventory.movementRecordedToast);
      closeModal();
      await loadData();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const selectedProduct = productMap.get(effectiveProductId);

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.inventory.title}
        subtitle={t.inventory.subtitle}
        actions={
          <button
            type="button"
            onClick={openModal}
            disabled={products.length === 0}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:opacity-50"
          >
            <Plus className="h-4 w-4" />
            <span>{t.inventory.recordMovement}</span>
          </button>
        }
      />

      {/* Tabs */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex rounded-xl border border-slate-200 bg-white p-1">
          <button
            type="button"
            onClick={() => setTab("movements")}
            className={`rounded-lg px-3.5 py-1.5 text-sm font-semibold transition ${
              tab === "movements"
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            {t.inventory.movementsTab}
          </button>
          <button
            type="button"
            onClick={() => setTab("report")}
            className={`rounded-lg px-3.5 py-1.5 text-sm font-semibold transition ${
              tab === "report"
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            {t.inventory.reportTab}
          </button>
        </div>

        {tab === "movements" ? (
          <div className="flex flex-wrap items-center gap-2.5">
            <select
              value={filterProductId}
              onChange={(e) => setFilterProductId(e.target.value)}
              className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="">{t.inventory.filterProduct}</option>
              {products.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
            <select
              value={filterType}
              onChange={(e) => setFilterType(e.target.value as StockMovementType | "")}
              className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="">{t.inventory.filterType}</option>
              {ALL_TYPES.map((mt) => (
                <option key={mt} value={mt}>
                  {t.enums.stockMovementType[mt]}
                </option>
              ))}
            </select>
          </div>
        ) : (
          <div className="flex items-center gap-2">
            <label className="text-xs font-medium text-slate-500">
              {t.dashboard.threshold}:
            </label>
            <select
              value={threshold}
              onChange={(e) => setThreshold(Number(e.target.value))}
              className="rounded-xl border border-slate-300 bg-white px-3 py-1.5 text-sm font-semibold text-slate-700"
            >
              {[5, 10, 20, 50].map((v) => (
                <option key={v} value={v}>
                  {v}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : tab === "movements" ? (
        <div className="space-y-3">
          <p className="text-xs font-medium text-slate-500">
            {t.inventory.retentionNotice}
          </p>
          {movements.length === 0 ? (
            <EmptyState title={t.common.noData} icon={<Boxes className="h-6 w-6" />} />
          ) : (
          <>
            <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-5 py-3.5">{t.common.date}</th>
                      <th className="px-4 py-3.5">{t.inventory.product}</th>
                      <th className="px-4 py-3.5">{t.inventory.movementType}</th>
                      <th className="px-4 py-3.5 text-right">{t.inventory.previousQty}</th>
                      <th className="px-4 py-3.5 text-right">{t.inventory.change}</th>
                      <th className="px-4 py-3.5 text-right">{t.inventory.newQty}</th>
                      <th className="px-5 py-3.5">{t.inventory.reason}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {movements.map((m) => (
                      <tr key={m.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5 text-slate-600">
                          {formatDateTime(m.createdAt, locale)}
                        </td>
                        <td className="px-4 py-3.5 font-semibold text-slate-900">
                          {productMap.get(m.productId)?.name || m.productId.slice(0, 8)}
                        </td>
                        <td className="px-4 py-3.5">
                          <EnumBadge
                            category="stockMovementType"
                            value={m.movementType}
                          />
                        </td>
                        <td className="tabular-nums px-4 py-3.5 text-right text-slate-500">
                          {m.previousQuantity}
                        </td>
                        <td
                          className={`tabular-nums px-4 py-3.5 text-right font-bold ${
                            m.quantityChange >= 0 ? "text-emerald-700" : "text-rose-700"
                          }`}
                        >
                          {m.quantityChange > 0 ? `+${m.quantityChange}` : m.quantityChange}
                        </td>
                        <td className="tabular-nums px-4 py-3.5 text-right font-semibold text-slate-900">
                          {m.newQuantity}
                        </td>
                        <td className="max-w-xs truncate px-5 py-3.5 text-slate-500">
                          {m.reason || "—"}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="space-y-3 md:hidden">
              {movements.map((m) => (
                <div
                  key={m.id}
                  className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-semibold text-slate-900">
                        {productMap.get(m.productId)?.name || m.productId.slice(0, 8)}
                      </p>
                      <p className="text-xs text-slate-500">
                        {formatDateTime(m.createdAt, locale)}
                      </p>
                    </div>
                    <EnumBadge category="stockMovementType" value={m.movementType} />
                  </div>
                  <div className="mt-3 flex items-center justify-between text-xs">
                    <span className="text-slate-500">
                      {m.previousQuantity} → <strong>{m.newQuantity}</strong>
                    </span>
                    <span
                      className={`tabular-nums text-sm font-bold ${
                        m.quantityChange >= 0 ? "text-emerald-700" : "text-rose-700"
                      }`}
                    >
                      {m.quantityChange > 0 ? `+${m.quantityChange}` : m.quantityChange}
                    </span>
                  </div>
                  {m.reason && <p className="mt-1.5 text-xs text-slate-500">{m.reason}</p>}
                </div>
              ))}
            </div>
          </>
          )}
        </div>
      ) : report ? (
        <div className="space-y-4">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <div className="rounded-2xl border border-slate-200 bg-white p-4">
              <p className="text-xs text-slate-500">{t.dashboard.totalProducts}</p>
              <p className="tabular-nums mt-1 text-xl font-bold text-slate-900">
                {report.totalProducts}
              </p>
            </div>
            <div className="rounded-2xl border border-slate-200 bg-white p-4">
              <p className="text-xs text-slate-500">{t.dashboard.totalUnits}</p>
              <p className="tabular-nums mt-1 text-xl font-bold text-slate-900">
                {report.totalUnitsInStock}
              </p>
            </div>
            <div className="rounded-2xl border border-slate-200 bg-white p-4">
              <p className="text-xs text-slate-500">{t.dashboard.inventoryValue}</p>
              <p className="tabular-nums mt-1 text-xl font-bold text-indigo-700">
                {formatCurrency(report.totalInventoryValue)}
              </p>
            </div>
            <div className="rounded-2xl border border-slate-200 bg-white p-4">
              <p className="text-xs text-slate-500">
                {t.dashboard.outOfStock} / {t.dashboard.lowStock}
              </p>
              <p className="tabular-nums mt-1 text-xl font-bold text-rose-700">
                {report.outOfStockCount} / {report.lowStockCount}
              </p>
            </div>
          </div>

          <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
            <div className="overflow-x-auto">
              <table className="w-full min-w-[540px] text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.products.productName}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.quantity}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.unitPrice}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.stockValue}</th>
                    <th className="px-5 py-3.5">{t.inventory.stockStatus}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {report.products.map((item) => (
                    <tr key={item.productId} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5 font-semibold text-slate-900">{item.name}</td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-semibold">
                        {item.quantity}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right text-slate-600">
                        {formatCurrency(item.unitPrice)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-medium text-slate-900">
                        {formatCurrency(item.totalValue)}
                      </td>
                      <td className="px-5 py-3.5">
                        <StatusBadge
                          label={item.stockStatus}
                          tone={
                            item.quantity === 0
                              ? "danger"
                              : item.quantity <= threshold
                              ? "warning"
                              : "success"
                          }
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : null}

      {/* Record Movement Modal */}
      <Modal
        open={isModalOpen}
        onClose={closeModal}
        title={t.inventory.recordMovement}
        footer={
          <>
            <button
              type="button"
              onClick={closeModal}
              disabled={submitting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="movement-form"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="movement-form" onSubmit={handleRecord} className="space-y-4">
          <FormField label={t.inventory.product} error={fieldErrors.productId} required>
            <select
              required
              value={effectiveProductId}
              onChange={(e) => setProductId(e.target.value)}
              className={inputClassName}
            >
              {products.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} ({p.quantity})
                </option>
              ))}
            </select>
          </FormField>

          <FormField
            label={t.inventory.movementType}
            error={fieldErrors.movementType}
            required
          >
            <select
              value={movementType}
              onChange={(e) => setMovementType(e.target.value as StockMovementType)}
              className={inputClassName}
            >
              {MANUAL_TYPES.map((mt) => (
                <option key={mt} value={mt}>
                  {t.enums.stockMovementType[mt]}
                </option>
              ))}
            </select>
          </FormField>

          <FormField
            label={t.inventory.quantityChange}
            error={fieldErrors.quantityChange}
            hint={
              movementType === "ADJUSTMENT"
                ? t.inventory.quantityHintAdjustment
                : t.inventory.quantityHintPurchaseReturn
            }
            required
          >
            <input
              type="number"
              step="1"
              min={movementType === "ADJUSTMENT" ? undefined : 1}
              required
              value={quantityChange}
              onChange={(e) => setQuantityChange(e.target.value)}
              className={`${inputClassName} tabular-nums`}
            />
          </FormField>

          {selectedProduct && (
            <div className="rounded-xl bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
              {t.inventory.projectedStock}:{" "}
              <strong className="tabular-nums text-slate-900">
                {selectedProduct.quantity + (Number(quantityChange) || 0)}
              </strong>
            </div>
          )}

          <FormField label={t.inventory.reason} error={fieldErrors.reason} hint={t.common.optional}>
            <input
              type="text"
              maxLength={255}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>
    </AppShell>
  );
}

export default function InventoryPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <InventoryContent />
    </Suspense>
  );
}
