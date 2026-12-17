"use client";

import React from "react";
import type { AddressDto } from "@/types/api";
import { useLocale } from "@/lib/i18n";
import { FormField, inputClassName } from "./FormField";

export function AddressFields({
  value,
  onChange,
  fieldErrors = {},
  prefix = "address.",
}: {
  value: AddressDto;
  onChange: (next: AddressDto) => void;
  fieldErrors?: Record<string, string>;
  prefix?: string;
}) {
  const { t } = useLocale();
  const update = (key: keyof AddressDto, val: string) => {
    onChange({ ...value, [key]: val });
  };

  return (
    <div className="space-y-3 rounded-xl border border-slate-200 bg-slate-50/60 p-3.5">
      <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
        {t.customers.address}
      </p>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <FormField
          label={t.customers.postalCode}
          error={fieldErrors[`${prefix}postalCode`]}
        >
          <input
            type="text"
            maxLength={9}
            placeholder="00000-000"
            value={value.postalCode || ""}
            onChange={(e) => update("postalCode", e.target.value)}
            className={inputClassName}
          />
        </FormField>
        <div className="sm:col-span-2">
          <FormField label={t.customers.street} error={fieldErrors[`${prefix}street`]}>
            <input
              type="text"
              maxLength={150}
              value={value.street || ""}
              onChange={(e) => update("street", e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <FormField label={t.customers.number} error={fieldErrors[`${prefix}number`]}>
          <input
            type="text"
            maxLength={20}
            value={value.number || ""}
            onChange={(e) => update("number", e.target.value)}
            className={inputClassName}
          />
        </FormField>
        <div className="sm:col-span-2">
          <FormField
            label={t.customers.complement}
            error={fieldErrors[`${prefix}complement`]}
          >
            <input
              type="text"
              maxLength={100}
              value={value.complement || ""}
              onChange={(e) => update("complement", e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <FormField
          label={t.customers.neighborhood}
          error={fieldErrors[`${prefix}neighborhood`]}
        >
          <input
            type="text"
            maxLength={100}
            value={value.neighborhood || ""}
            onChange={(e) => update("neighborhood", e.target.value)}
            className={inputClassName}
          />
        </FormField>
        <FormField label={t.customers.city} error={fieldErrors[`${prefix}city`]}>
          <input
            type="text"
            maxLength={100}
            value={value.city || ""}
            onChange={(e) => update("city", e.target.value)}
            className={inputClassName}
          />
        </FormField>
        <FormField label={t.customers.state} error={fieldErrors[`${prefix}state`]}>
          <input
            type="text"
            maxLength={2}
            placeholder="SP"
            value={value.state || ""}
            onChange={(e) => update("state", e.target.value.toUpperCase())}
            className={`${inputClassName} uppercase`}
          />
        </FormField>
      </div>
    </div>
  );
}
