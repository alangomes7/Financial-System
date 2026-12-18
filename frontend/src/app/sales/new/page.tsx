"use client";

import React, { Suspense, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { ArrowLeft, CheckCircle2, Plus, ShieldCheck, Trash2 } from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { customersApi, inventoryApi, productsApi, salesApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  formatCpf,
  formatCurrency,
  formatDate,
  toIsoInstantFromLocalInput,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  ProductResponse,
  StockValidationResult,
} from "@/types/api";

interface DraftItemRow {
  key: string;
  productId: string;
  quantity: number;
}

import {
  applyPaymentDayToDateString,
  extractDayOfMonth,
  generateInstallmentSchedulePreview,
  getDefaultFirstDueDate,
  isValidPaymentDay,
  MAX_PAYMENT_DAY,
  MIN_PAYMENT_DAY,
} from "@/lib/installment-schedule";

const PAYMENT_DAY_OPTIONS = Array.from(
  { length: MAX_PAYMENT_DAY - MIN_PAYMENT_DAY + 1 },
  (_, idx) => MIN_PAYMENT_DAY + idx
);

function NewSaleContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const preselectedCustomerId = searchParams.get("customerId") || "";

  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [loading, setLoading] = useState(true);

  const [customerId, setCustomerId] = useState(preselectedCustomerId);
  const [saleDate, setSaleDate] = useState("");
  const [discountAmount, setDiscountAmount] = useState("0.00");
  const [notes, setNotes] = useState("");
  const [items, setItems] = useState<DraftItemRow[]>([]);
  const [installmentCount, setInstallmentCount] = useState(1);
  const [firstDueDate, setFirstDueDate] = useState(() => getDefaultFirstDueDate());
  const [paymentDay, setPaymentDay] = useState<number>(
    () => extractDayOfMonth(getDefaultFirstDueDate()) ?? 15
  );
  const [confirmOnCreate, setConfirmOnCreate] = useState(true);

  const [validationResults, setValidationResults] = useState<
    StockValidationResult[] | null
  >(null);
  const [validating, setValidating] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    let active = true;
    async function load() {
      setLoading(true);
      try {
        const [custs, prods] = await Promise.all([
          customersApi.list(),
          productsApi.list(),
        ]);
        if (!active) return;
        setCustomers(custs);
        setProducts(prods);
        if (preselectedCustomerId) {
          setCustomerId(preselectedCustomerId);
        } else if (custs.length > 0) {
          setCustomerId((prev) => prev || custs[0].id);
        }
        if (prods.length > 0) {
          setItems([
            {
              key: `${Date.now()}`,
              productId: prods[0].id,
              quantity: 1,
            },
          ]);
        }
      } catch (err) {
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) setLoading(false);
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [preselectedCustomerId, toast, t.common.unexpectedError]);

  const productMap = useMemo(() => {
    const map = new Map<string, ProductResponse>();
    for (const p of products) map.set(p.id, p);
    return map;
  }, [products]);

  const estimatedSubtotal = useMemo(() => {
    return items.reduce((acc, row) => {
      const p = productMap.get(row.productId);
      if (!p) return acc;
      return acc + Number(p.price) * (Number(row.quantity) || 0);
    }, 0);
  }, [items, productMap]);

  const discountVal = Math.max(0, Number(discountAmount) || 0);
  const estimatedTotal = Math.max(0, estimatedSubtotal - discountVal);

  const firstDueDay = extractDayOfMonth(firstDueDate);
  const hasInvalidDueDay = firstDueDay !== null && !isValidPaymentDay(firstDueDay);

  const schedulePreview = useMemo(() => {
    return generateInstallmentSchedulePreview(
      estimatedTotal,
      installmentCount,
      firstDueDate,
      paymentDay
    );
  }, [estimatedTotal, firstDueDate, installmentCount, paymentDay]);

  const handleFirstDueDateChange = (nextDate: string) => {
    setFirstDueDate(nextDate);
    const day = extractDayOfMonth(nextDate);
    if (day !== null && isValidPaymentDay(day)) {
      setPaymentDay(day);
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next.firstDueDate;
        delete next.paymentDay;
        return next;
      });
    } else if (day !== null) {
      setFieldErrors((prev) => ({
        ...prev,
        firstDueDate: t.sales.paymentDayInvalid,
      }));
    }
  };

  const handlePaymentDayChange = (nextDay: number) => {
    if (!isValidPaymentDay(nextDay)) return;
    setPaymentDay(nextDay);
    setFirstDueDate((prev) => applyPaymentDayToDateString(prev, nextDay));
    setFieldErrors((prev) => {
      const next = { ...prev };
      delete next.firstDueDate;
      delete next.paymentDay;
      return next;
    });
  };

  const addItemRow = () => {
    if (products.length === 0) return;
    setItems((prev) => [
      ...prev,
      {
        key: `${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        productId: products[0].id,
        quantity: 1,
      },
    ]);
    setValidationResults(null);
  };

  const removeItemRow = (key: string) => {
    setItems((prev) => prev.filter((r) => r.key !== key));
    setValidationResults(null);
  };

  const updateItemRow = (key: string, patch: Partial<DraftItemRow>) => {
    setItems((prev) => prev.map((r) => (r.key === key ? { ...r, ...patch } : r)));
    setValidationResults(null);
  };

  const handleValidateStock = async () => {
    if (items.length === 0) return;
    setValidating(true);
    try {
      const res = await inventoryApi.validateStock({
        items: items.map((i) => ({
          productId: i.productId,
          requestedQuantity: Math.max(1, Number(i.quantity) || 1),
        })),
      });
      setValidationResults(res);
      const allOk = res.every((r) => r.sufficient);
      if (allOk) {
        toast.success(t.sales.stockValid);
      } else {
        toast.warning(t.sales.stockInsufficient);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setValidating(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (hasInvalidDueDay || !isValidPaymentDay(paymentDay)) {
      setFieldErrors((prev) => ({
        ...prev,
        firstDueDate: t.sales.paymentDayInvalid,
      }));
      toast.error(t.sales.paymentDayInvalid);
      return;
    }
    setSubmitting(true);
    setFieldErrors({});
    try {
      const created = await salesApi.create({
        customerId,
        saleDate: toIsoInstantFromLocalInput(saleDate),
        discountAmount: discountVal,
        notes: notes.trim() || null,
        items: items.map((i) => ({
          productId: i.productId,
          quantity: Math.max(1, Number(i.quantity) || 1),
        })),
        installmentCount: Math.max(1, Math.min(120, Number(installmentCount) || 1)),
        firstDueDate,
        installmentIntervalDays: null,
        confirm: confirmOnCreate,
        paymentDay,
      });
      toast.success(t.sales.createdToast);
      router.push(`/sales/detail?id=${created.id}`);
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

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <div className="mb-4">
        <Link
          href="/sales"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>{t.common.back}</span>
        </Link>
      </div>

      <PageHeader title={t.sales.newSale} subtitle={t.sales.builderSubtitle} />

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : (
        <form onSubmit={handleSubmit} className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <div className="space-y-6 xl:col-span-8">
            {/* Customer & Sale Metadata */}
            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField label={t.sales.customer} error={fieldErrors.customerId} required>
                  <select
                    required
                    value={customerId}
                    onChange={(e) => setCustomerId(e.target.value)}
                    className={inputClassName}
                  >
                    <option value="">{t.sales.selectCustomer}</option>
                    {customers.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name} ({formatCpf(c.cpf)})
                      </option>
                    ))}
                  </select>
                </FormField>

                <FormField label={t.sales.saleDate} hint={t.common.optional}>
                  <input
                    type="datetime-local"
                    value={saleDate}
                    onChange={(e) => setSaleDate(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>

              <FormField label={t.common.notes} hint={t.common.optional}>
                <textarea
                  rows={2}
                  maxLength={2000}
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  className={inputClassName}
                />
              </FormField>
            </div>

            {/* Items */}
            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-base font-bold text-slate-900">
                  {t.sales.itemsTitle}
                </h2>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => void handleValidateStock()}
                    disabled={validating || items.length === 0}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <ShieldCheck className="h-3.5 w-3.5 text-indigo-600" />
                    <span>{t.sales.validateStock}</span>
                  </button>
                  <button
                    type="button"
                    onClick={addItemRow}
                    disabled={products.length === 0}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    <span>{t.sales.addItem}</span>
                  </button>
                </div>
              </div>

              <div className="space-y-3">
                {items.map((row) => {
                  const prod = productMap.get(row.productId);
                  const lineSubtotal = prod ? Number(prod.price) * (row.quantity || 0) : 0;
                  const valRes = validationResults?.find(
                    (v) => v.productId === row.productId
                  );

                  return (
                    <div
                      key={row.key}
                      className="rounded-xl border border-slate-200 bg-slate-50/50 p-3"
                    >
                      <div className="grid grid-cols-1 gap-3 sm:grid-cols-12 sm:items-center">
                        <div className="sm:col-span-6">
                          <select
                            required
                            value={row.productId}
                            onChange={(e) =>
                              updateItemRow(row.key, { productId: e.target.value })
                            }
                            className={inputClassName}
                          >
                            <option value="">{t.sales.selectProduct}</option>
                            {products.map((p) => (
                              <option key={p.id} value={p.id}>
                                {p.name} — {formatCurrency(p.price)} ({t.sales.available}:{" "}
                                {p.quantity})
                              </option>
                            ))}
                          </select>
                        </div>

                        <div className="flex items-center gap-2 sm:col-span-3">
                          <label className="text-xs font-semibold text-slate-500 sm:hidden">
                            {t.sales.qty}:
                          </label>
                          <input
                            type="number"
                            min={1}
                            step={1}
                            required
                            value={row.quantity}
                            onChange={(e) =>
                              updateItemRow(row.key, {
                                quantity: Math.max(1, Number(e.target.value) || 1),
                              })
                            }
                            className={`${inputClassName} tabular-nums`}
                          />
                        </div>

                        <div className="flex items-center justify-between gap-2 sm:col-span-3 sm:justify-end">
                          <span className="tabular-nums text-sm font-bold text-slate-900">
                            {formatCurrency(lineSubtotal)}
                          </span>
                          {items.length > 1 && (
                            <button
                              type="button"
                              onClick={() => removeItemRow(row.key)}
                              className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                              aria-label="Remove item"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          )}
                        </div>
                      </div>

                      {valRes && (
                        <p
                          className={`mt-2 text-xs font-medium ${
                            valRes.sufficient ? "text-emerald-700" : "text-rose-700"
                          }`}
                        >
                          {valRes.sufficient ? "✓ " : "⚠ "}
                          {valRes.productName}: {t.sales.available} {valRes.availableQuantity} /{" "}
                          {t.sales.qty} {valRes.requestedQuantity}
                        </p>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Installment Plan */}
            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
              <h2 className="text-base font-bold text-slate-900">
                {t.sales.installmentPlan}
              </h2>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <FormField
                  label={t.sales.installmentCount}
                  error={fieldErrors.installmentCount}
                  required
                >
                  <input
                    type="number"
                    min={1}
                    max={120}
                    required
                    value={installmentCount}
                    onChange={(e) =>
                      setInstallmentCount(Math.max(1, Math.min(120, Number(e.target.value) || 1)))
                    }
                    className={`${inputClassName} tabular-nums`}
                  />
                </FormField>

                <FormField
                  label={t.sales.firstDueDate}
                  error={fieldErrors.firstDueDate}
                  required
                >
                  <input
                    type="date"
                    required
                    value={firstDueDate}
                    onChange={(e) => handleFirstDueDateChange(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>

                <FormField
                  label={t.sales.paymentDay}
                  hint={t.sales.paymentDayHint}
                  error={fieldErrors.paymentDay}
                  required
                >
                  <select
                    value={paymentDay}
                    onChange={(e) => handlePaymentDayChange(Number(e.target.value))}
                    className={inputClassName}
                  >
                    {PAYMENT_DAY_OPTIONS.map((day) => (
                      <option key={day} value={day}>
                        {t.sales.paymentDayOption} {String(day).padStart(2, "0")}
                      </option>
                    ))}
                  </select>
                </FormField>
              </div>
            </div>
          </div>

          {/* Summary Sidebar */}
          <div className="space-y-6 xl:col-span-4">
            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
              <h2 className="text-base font-bold text-slate-900">{t.common.total}</h2>

              <div className="space-y-2.5 text-sm">
                <div className="flex items-center justify-between text-slate-600">
                  <span>{t.sales.subtotal}</span>
                  <span className="tabular-nums font-medium text-slate-900">
                    {formatCurrency(estimatedSubtotal)}
                  </span>
                </div>

                <FormField label={t.sales.discount} error={fieldErrors.discountAmount}>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    value={discountAmount}
                    onChange={(e) => setDiscountAmount(e.target.value)}
                    className={`${inputClassName} tabular-nums`}
                  />
                </FormField>

                <div className="flex items-center justify-between border-t border-slate-200 pt-3 text-base font-bold text-slate-900">
                  <span>{t.sales.totalAmount}</span>
                  <span className="tabular-nums text-indigo-700">
                    {formatCurrency(estimatedTotal)}
                  </span>
                </div>
              </div>

              <label className="flex cursor-pointer items-start gap-2.5 rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={confirmOnCreate}
                  onChange={(e) => setConfirmOnCreate(e.target.checked)}
                  className="mt-0.5 h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                <span>{t.sales.confirmImmediately}</span>
              </label>

              <button
                type="submit"
                disabled={submitting || !customerId || items.length === 0 || hasInvalidDueDay}
                className="flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:opacity-50"
              >
                <CheckCircle2 className="h-4 w-4" />
                <span>{submitting ? t.common.saving : t.sales.createSaleSubmit}</span>
              </button>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-bold text-slate-900">
                  {t.sales.schedulePreview}
                </h3>
                <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-semibold text-indigo-700">
                  {schedulePreview.length} {t.sales.allInstallmentsCount}
                </span>
              </div>
              <p className="mt-0.5 text-[11px] text-slate-400">
                {t.sales.previewDisclaimer}
              </p>
              <div className="mt-3 max-h-80 space-y-1.5 overflow-y-auto pr-1">
                {schedulePreview.map((inst) => (
                  <div
                    key={inst.number}
                    className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-1.5 text-xs"
                  >
                    <span className="font-medium text-slate-600">
                      #{inst.number} · {formatDate(inst.dueDate, locale)}
                    </span>
                    <span className="tabular-nums font-semibold text-slate-900">
                      {formatCurrency(inst.amount)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </form>
      )}
    </AppShell>
  );
}

export default function NewSalePage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <NewSaleContent />
    </Suspense>
  );
}
