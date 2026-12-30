"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams, type ReadonlyURLSearchParams } from "next/navigation";
import { ArrowUpDown, Ban, Edit2, Package, Plus, Search, Trash2 } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { CurrencyInput } from "@/components/ui/CurrencyInput";
import { centsToApiNumber, decimalToCents } from "@/lib/currency";
import { inventoryApi, productsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { formatCurrency } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { ProductResponse, StockMovementType } from "@/types/api";

const MANUAL_MOVEMENT_TYPES: StockMovementType[] = ["PURCHASE", "RETURN", "ADJUSTMENT"];

function ProductsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { t } = useLocale();
  const toast = useToast();

  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [search, setSearch] = useState("");
  const [showInactive, setShowInactive] = useState(false);
  const [loading, setLoading] = useState(true);

  const [modalOpen, setModalOpen] = useState(false);
  const [dismissedParams, setDismissedParams] = useState<ReadonlyURLSearchParams | null>(null);
  const [editing, setEditing] = useState<ProductResponse | null>(null);
  const [name, setName] = useState("");
  const [quantity, setQuantity] = useState("0");
  const [priceCents, setPriceCents] = useState<number | null>(0);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  // Quick stock adjustment modal
  const [stockTarget, setStockTarget] = useState<ProductResponse | null>(null);
  const [movementType, setMovementType] = useState<StockMovementType>("ADJUSTMENT");
  const [qtyChange, setQtyChange] = useState("1");
  const [reason, setReason] = useState("");
  const [adjusting, setAdjusting] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState<ProductResponse | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState<ProductResponse | null>(null);
  const [deactivating, setDeactivating] = useState(false);

  const fetchProducts = useCallback(
    async (query: string, includeInactive: boolean) => {
      setLoading(true);
      try {
        const res = await productsApi.list(query.trim() || undefined, includeInactive);
        setProducts(res);
      } catch (err) {
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        setLoading(false);
      }
    },
    [toast, t.common.unexpectedError]
  );

  useEffect(() => {
    const timer = setTimeout(() => {
      void fetchProducts(search, showInactive);
    }, 250);
    return () => clearTimeout(timer);
  }, [fetchProducts, search, showInactive]);

  const isUrlCreateOpen =
    searchParams.get("action") === "new" && dismissedParams !== searchParams;
  const isModalOpen = modalOpen || isUrlCreateOpen;

  const resetFormFields = () => {
    setEditing(null);
    setName("");
    setQuantity("0");
    setPriceCents(0);
    setFieldErrors({});
  };

  const openCreateModal = () => {
    resetFormFields();
    setModalOpen(true);
  };

  const openEditModal = (p: ProductResponse) => {
    setEditing(p);
    setName(p.name);
    setQuantity(String(p.quantity));
    setPriceCents(decimalToCents(p.price));
    setFieldErrors({});
    setModalOpen(true);
  };

  const closeModal = () => {
    setModalOpen(false);
    setDismissedParams(searchParams);
    resetFormFields();
    if (searchParams.get("action") === "new") {
      router.replace("/products");
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setFieldErrors({});
    try {
      if (editing) {
        await productsApi.update(editing.id, {
          name: name.trim(),
          price: centsToApiNumber(priceCents ?? 0),
        });
        toast.success(t.products.updatedToast);
      } else {
        await productsApi.create({
          name: name.trim(),
          quantity: Number(quantity),
          price: centsToApiNumber(priceCents ?? 0),
        });
        toast.success(t.products.createdToast);
      }
      closeModal();
      await fetchProducts(search, showInactive);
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

  const openAdjustStock = (p: ProductResponse) => {
    setStockTarget(p);
    setMovementType("ADJUSTMENT");
    setQtyChange("1");
    setReason("");
  };

  const handleAdjustStock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!stockTarget) return;
    setAdjusting(true);
    try {
      await inventoryApi.recordMovement({
        productId: stockTarget.id,
        movementType,
        quantityChange: Number(qtyChange),
        reason: reason.trim() || null,
      });
      toast.success(t.inventory.movementRecordedToast);
      setStockTarget(null);
      await fetchProducts(search, showInactive);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setAdjusting(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await productsApi.delete(deleteTarget.id);
      toast.success(t.products.deletedToast);
      setDeleteTarget(null);
      await fetchProducts(search, showInactive);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeleting(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivating(true);
    try {
      await productsApi.deactivate(deactivateTarget.id);
      toast.success(t.common.deactivatedToast);
      setDeactivateTarget(null);
      await fetchProducts(search, showInactive);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeactivating(false);
    }
  };

  const renderStockBadge = (qty: number) => {
    if (qty === 0) {
      return <StatusBadge label={t.products.outOfStockBadge} tone="danger" />;
    }
    if (qty <= 5) {
      return <StatusBadge label={t.products.lowStockBadge} tone="warning" />;
    }
    return <StatusBadge label={t.products.inStockBadge} tone="success" />;
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.products.title}
        subtitle={t.products.subtitle}
        actions={
          <button
            type="button"
            onClick={openCreateModal}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" />
            <span>{t.products.newProduct}</span>
          </button>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-4">
        <div className="relative w-full max-w-md flex-1">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder={t.products.searchPlaceholder}
            className={`${inputClassName} pl-10`}
          />
        </div>
        <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-slate-600">
          <input
            type="checkbox"
            checked={showInactive}
            onChange={(e) => setShowInactive(e.target.checked)}
            className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
          />
          <span>{t.common.showInactive}</span>
        </label>
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : products.length === 0 ? (
        <EmptyState
          title={t.common.noData}
          icon={<Package className="h-6 w-6" />}
          action={
            <button
              type="button"
              onClick={openCreateModal}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.products.newProduct}</span>
            </button>
          }
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.products.productName}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.unitPrice}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.quantity}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5 text-right">{t.products.stockValue}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {products.map((p) => {
                    const isInactive = p.active === false;
                    return (
                    <tr key={p.id} className={`hover:bg-slate-50/70 ${isInactive ? "opacity-70" : ""}`}>
                      <td className="px-5 py-3.5 font-semibold text-slate-900">
                        <div className="flex flex-wrap items-center gap-2">
                          <span>{p.name}</span>
                          {isInactive && <StatusBadge label={t.common.inactiveBadge} tone="neutral" />}
                        </div>
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right text-slate-700">
                        {formatCurrency(p.price)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-semibold text-slate-900">
                        {p.quantity}
                      </td>
                      <td className="px-4 py-3.5">{renderStockBadge(p.quantity)}</td>
                      <td className="tabular-nums px-4 py-3.5 text-right font-medium text-slate-700">
                        {formatCurrency(Number(p.price) * p.quantity)}
                      </td>
                      <td className="px-5 py-3.5">
                        {!isInactive && (
                          <div className="flex items-center justify-end gap-1.5">
                            <button
                              type="button"
                              onClick={() => openAdjustStock(p)}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                            >
                              <ArrowUpDown className="h-3.5 w-3.5" />
                              <span>{t.products.adjustStock}</span>
                            </button>
                            <button
                              type="button"
                              onClick={() => openEditModal(p)}
                              title={t.common.edit}
                              className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-900"
                            >
                              <Edit2 className="h-4 w-4" />
                            </button>
                            {p.hasHistoricalRecords ? (
                              <button
                                type="button"
                                onClick={() => setDeactivateTarget(p)}
                                title={t.common.cannotDeleteMessage}
                                className="rounded-lg p-1.5 text-amber-600 hover:bg-amber-50 hover:text-amber-700"
                              >
                                <Ban className="h-4 w-4" />
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => setDeleteTarget(p)}
                                title={t.common.delete}
                                className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                              >
                                <Trash2 className="h-4 w-4" />
                              </button>
                            )}
                          </div>
                        )}
                      </td>
                    </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {products.map((p) => {
              const isInactive = p.active === false;
              return (
              <div
                key={p.id}
                className={`rounded-2xl border border-slate-200 bg-white p-4 shadow-xs ${isInactive ? "opacity-70" : ""}`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-base font-semibold text-slate-900">{p.name}</p>
                      {isInactive && <StatusBadge label={t.common.inactiveBadge} tone="neutral" />}
                    </div>
                    <p className="tabular-nums text-sm font-medium text-indigo-700">
                      {formatCurrency(p.price)}
                    </p>
                  </div>
                  {renderStockBadge(p.quantity)}
                </div>
                <div className="mt-3 flex items-center justify-between text-xs text-slate-600">
                  <span>
                    {t.products.quantity}:{" "}
                    <strong className="tabular-nums text-slate-900">{p.quantity}</strong>
                  </span>
                  {!isInactive && (
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => openAdjustStock(p)}
                        className="rounded-lg border border-slate-200 px-2.5 py-1.5 font-medium text-slate-700"
                      >
                        {t.products.adjustStock}
                      </button>
                      <button
                        type="button"
                        onClick={() => openEditModal(p)}
                        className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100"
                      >
                        <Edit2 className="h-4 w-4" />
                      </button>
                      {p.hasHistoricalRecords ? (
                        <button
                          type="button"
                          onClick={() => setDeactivateTarget(p)}
                          title={t.common.cannotDeleteMessage}
                          className="rounded-lg p-1.5 text-amber-600 hover:bg-amber-50"
                        >
                          <Ban className="h-4 w-4" />
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setDeleteTarget(p)}
                          className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-50"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
              );
            })}
          </div>
        </>
      )}

      {/* Create / Edit Product Modal */}
      <Modal
        open={isModalOpen}
        onClose={closeModal}
        title={editing ? t.products.editProduct : t.products.newProduct}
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
              form="product-form"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="product-form" onSubmit={handleSave} className="space-y-4">
          <FormField label={t.products.productName} error={fieldErrors.name} required>
            <input
              type="text"
              required
              maxLength={150}
              value={name}
              onChange={(e) => setName(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.products.unitPrice} error={fieldErrors.price} required>
              <CurrencyInput
                valueCents={priceCents}
                onChangeCents={setPriceCents}
                required
              />
            </FormField>

            {!editing && (
              <FormField label={t.products.quantity} error={fieldErrors.quantity} required>
                <input
                  type="number"
                  step="1"
                  min="0"
                  required
                  value={quantity}
                  onChange={(e) => setQuantity(e.target.value)}
                  className={`${inputClassName} tabular-nums`}
                />
              </FormField>
            )}
          </div>

          {editing && (
            <p className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">
              {t.products.editStockHint}
            </p>
          )}
        </form>
      </Modal>

      {/* Quick Adjust Stock Modal */}
      <Modal
        open={Boolean(stockTarget)}
        onClose={() => setStockTarget(null)}
        title={t.inventory.recordMovement}
        subtitle={
          stockTarget
            ? `${stockTarget.name} · ${t.products.quantity}: ${stockTarget.quantity}`
            : undefined
        }
        footer={
          <>
            <button
              type="button"
              onClick={() => setStockTarget(null)}
              disabled={adjusting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="quick-stock-form"
              disabled={adjusting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {adjusting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="quick-stock-form" onSubmit={handleAdjustStock} className="space-y-4">
          <FormField label={t.inventory.movementType} required>
            <select
              value={movementType}
              onChange={(e) => setMovementType(e.target.value as StockMovementType)}
              className={inputClassName}
            >
              {MANUAL_MOVEMENT_TYPES.map((mt) => (
                <option key={mt} value={mt}>
                  {t.enums.stockMovementType[mt]}
                </option>
              ))}
            </select>
          </FormField>

          <FormField
            label={t.inventory.quantityChange}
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
              value={qtyChange}
              onChange={(e) => setQtyChange(e.target.value)}
              className={`${inputClassName} tabular-nums`}
            />
          </FormField>

          {stockTarget && (
            <div className="rounded-xl bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
              {t.inventory.projectedStock}:{" "}
              <strong className="tabular-nums text-slate-900">
                {stockTarget.quantity + (Number(qtyChange) || 0)}
              </strong>
            </div>
          )}

          <FormField label={t.inventory.reason} hint={t.common.optional}>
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

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        onConfirm={handleDelete}
        title={t.products.deleteTitle}
        message={t.products.deleteMessage}
        confirmLabel={t.common.delete}
        loading={deleting}
      />

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        onConfirm={handleDeactivate}
        title={t.common.cannotDeleteTitle}
        message={t.common.cannotDeleteMessage}
        confirmLabel={t.common.deactivate}
        loading={deactivating}
      />
    </AppShell>
  );
}

export default function ProductsPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <ProductsContent />
    </Suspense>
  );
}
