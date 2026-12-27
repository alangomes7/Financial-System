"use client";

import React, { useState } from "react";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { productsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { ProductResponse } from "@/types/api";

interface QuickAddProductModalProps {
  open: boolean;
  onClose: () => void;
  onCreated: (product: ProductResponse) => void;
  defaultQuantity?: number;
}

function QuickAddProductModalInner({
  onClose,
  onCreated,
  defaultQuantity = 1,
}: Omit<QuickAddProductModalProps, "open">) {
  const { t } = useLocale();
  const toast = useToast();

  const [name, setName] = useState("");
  const [quantity, setQuantity] = useState(String(defaultQuantity));
  const [price, setPrice] = useState("0.00");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    e.stopPropagation();

    const errors: Record<string, string> = {};
    const trimmedName = name.trim();
    const trimmedQty = quantity.trim();
    const normalizedPrice = price.trim().replace(",", ".");
    const parsedPrice = Number(normalizedPrice);

    if (!trimmedName) {
      errors.name = t.quickAdd.productNameRequired;
    }
    if (!/^\d+$/.test(trimmedQty)) {
      errors.quantity = t.quickAdd.productQuantityInvalid;
    }
    if (!normalizedPrice || !Number.isFinite(parsedPrice) || parsedPrice < 0) {
      errors.price = t.quickAdd.productPriceInvalid;
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      toast.error(Object.values(errors)[0]);
      return;
    }

    setFieldErrors({});
    setSubmitting(true);
    try {
      const created = await productsApi.create({
        name: trimmedName,
        quantity: Number.parseInt(trimmedQty, 10),
        price: Number(parsedPrice.toFixed(2)),
      });
      toast.success(t.products.createdToast);
      onCreated(created);
      onClose();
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
    <Modal
      open
      onClose={onClose}
      title={t.quickAdd.productTitle}
      subtitle={t.quickAdd.productSubtitle}
      size="sm"
      footer={
        <>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            {t.common.cancel}
          </button>
          <button
            type="submit"
            form="quick-add-product-form"
            disabled={submitting}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.quickAdd.saveAndSelect}
          </button>
        </>
      }
    >
      <form
        id="quick-add-product-form"
        onSubmit={(e) => void handleSubmit(e)}
        noValidate
        className="space-y-4"
      >
        <FormField label={t.products.productName} error={fieldErrors.name} required>
          <input
            type="text"
            maxLength={150}
            value={name}
            onChange={(e) => {
              setName(e.target.value);
              if (fieldErrors.name) {
                setFieldErrors((prev) => ({ ...prev, name: "" }));
              }
            }}
            className={inputClassName}
          />
        </FormField>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label={t.products.quantity} error={fieldErrors.quantity} required>
            <input
              type="number"
              min={0}
              step={1}
              value={quantity}
              onChange={(e) => {
                setQuantity(e.target.value);
                if (fieldErrors.quantity) {
                  setFieldErrors((prev) => ({ ...prev, quantity: "" }));
                }
              }}
              className={`${inputClassName} tabular-nums`}
            />
          </FormField>

          <FormField label={`${t.products.unitPrice} (R$)`} error={fieldErrors.price} required>
            <input
              type="number"
              min={0}
              step="0.01"
              value={price}
              onChange={(e) => {
                setPrice(e.target.value);
                if (fieldErrors.price) {
                  setFieldErrors((prev) => ({ ...prev, price: "" }));
                }
              }}
              className={`${inputClassName} tabular-nums`}
            />
          </FormField>
        </div>
      </form>
    </Modal>
  );
}

export function QuickAddProductModal({
  open,
  defaultQuantity = 1,
  ...props
}: QuickAddProductModalProps) {
  if (!open) return null;
  return (
    <QuickAddProductModalInner
      key={defaultQuantity}
      defaultQuantity={defaultQuantity}
      {...props}
    />
  );
}
