"use client";

import React, { useState } from "react";
import {
  formatBrlFromCents,
  maskBrlInput,
  parseBrlToCents,
} from "@/lib/currency";
import { inputClassName } from "@/components/ui/FormField";

export interface CurrencyInputProps {
  id?: string;
  name?: string;
  valueCents: number | null;
  onChangeCents: (cents: number | null) => void;
  placeholder?: string;
  disabled?: boolean;
  required?: boolean;
  className?: string;
  "aria-label"?: string;
  "aria-invalid"?: boolean;
  "data-testid"?: string;
}

export function CurrencyInput({
  id,
  name,
  valueCents,
  onChangeCents,
  placeholder = "R$ 0,00",
  disabled = false,
  required = false,
  className,
  "aria-label": ariaLabel,
  "aria-invalid": ariaInvalid,
  "data-testid": dataTestId,
}: CurrencyInputProps) {
  const [focused, setFocused] = useState(false);
  const [draft, setDraft] = useState("");

  const displayValue = focused
    ? draft
    : valueCents !== null && Number.isFinite(valueCents)
      ? formatBrlFromCents(valueCents)
      : "";

  const handleFocus = (e: React.FocusEvent<HTMLInputElement>) => {
    setFocused(true);
    const initial =
      valueCents !== null && Number.isFinite(valueCents)
        ? formatBrlFromCents(valueCents)
        : "";
    setDraft(initial);
    // Defer selection so user can immediately replace the current value when desired
    const input = e.currentTarget;
    requestAnimationFrame(() => {
      try {
        input.select();
      } catch {
        // ignore if unmounted
      }
    });
  };

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const raw = e.target.value;
    if (!raw.trim()) {
      setDraft("");
      onChangeCents(null);
      return;
    }

    const masked = maskBrlInput(raw);
    setDraft(masked);
    const cents = parseBrlToCents(masked);
    onChangeCents(cents);
  };

  const handleBlur = () => {
    setFocused(false);
    setDraft("");
  };

  return (
    <input
      id={id}
      name={name}
      type="text"
      inputMode="decimal"
      autoComplete="off"
      value={displayValue}
      placeholder={placeholder}
      disabled={disabled}
      required={required}
      onFocus={handleFocus}
      onChange={handleChange}
      onBlur={handleBlur}
      aria-label={ariaLabel}
      aria-invalid={ariaInvalid}
      data-testid={dataTestId}
      className={`${className ?? inputClassName} tabular-nums`}
    />
  );
}
