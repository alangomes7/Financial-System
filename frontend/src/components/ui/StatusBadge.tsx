"use client";

import React from "react";
import { useLocale } from "@/lib/i18n";

export type BadgeTone =
  | "neutral"
  | "info"
  | "success"
  | "warning"
  | "danger"
  | "purple";

const TONE_CLASSES: Record<BadgeTone, string> = {
  neutral: "bg-slate-100 text-slate-700 ring-slate-200",
  info: "bg-indigo-50 text-indigo-700 ring-indigo-200",
  success: "bg-emerald-50 text-emerald-700 ring-emerald-200",
  warning: "bg-amber-50 text-amber-800 ring-amber-200",
  danger: "bg-rose-50 text-rose-700 ring-rose-200",
  purple: "bg-violet-50 text-violet-700 ring-violet-200",
};

export function StatusBadge({
  label,
  tone = "neutral",
  dot = true,
}: {
  label: string;
  tone?: BadgeTone;
  dot?: boolean;
}) {
  const dotClass: Record<BadgeTone, string> = {
    neutral: "bg-slate-400",
    info: "bg-indigo-500",
    success: "bg-emerald-500",
    warning: "bg-amber-500",
    danger: "bg-rose-500",
    purple: "bg-violet-500",
  };

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset ${TONE_CLASSES[tone]}`}
    >
      {dot && <span className={`h-1.5 w-1.5 rounded-full ${dotClass[tone]}`} />}
      {label}
    </span>
  );
}

export function getStatusTone(status: string): BadgeTone {
  switch (status) {
    case "ACTIVE":
    case "CONFIRMED":
    case "PAID":
    case "FULLY_PAID":
    case "CONNECTED":
    case "DELIVERED":
    case "READ":
    case "IN_STOCK":
    case "PURCHASE":
    case "WHATSAPP":
      return "success";
    case "SENT":
    case "PROCESSING":
    case "PARTIALLY_PAID":
    case "RETURN":
    case "EMAIL":
    case "SMS":
      return "info";
    case "PENDING":
    case "DRAFT":
    case "UNPAID":
    case "LOW_STOCK":
    case "ADJUSTMENT":
    case "DUE_TODAY":
      return "warning";
    case "OVERDUE":
    case "FAILED":
    case "ERROR":
    case "OUT_OF_STOCK":
    case "REFUNDED":
      return "danger";
    case "CANCELLED":
    case "INACTIVE":
    case "DISCONNECTED":
    case "CANCELLATION":
    case "UPCOMING":
      return "neutral";
    case "SALE":
    case "SALLE":
    case "EXTERNAL":
      return "purple";
    default:
      return "neutral";
  }
}

export function EnumBadge({
  category,
  value,
}: {
  category:
    | "companyStatus"
    | "saleStatus"
    | "saleFinancialStatus"
    | "reservationStatus"
    | "reservationFinancialStatus"
    | "installmentStatus"
    | "upcomingPaymentStatus"
    | "paymentMethod"
    | "paymentStatus"
    | "stockMovementType";
  value: string;
}) {
  const { t } = useLocale();
  const dict = t.enums[category] as Record<string, string>;
  const label = dict[value] || value;
  return <StatusBadge label={label} tone={getStatusTone(value)} />;
}
