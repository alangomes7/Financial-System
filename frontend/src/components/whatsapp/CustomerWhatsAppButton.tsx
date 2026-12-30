"use client";

import React, { useState } from "react";
import { MessageCircle } from "lucide-react";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import {
  normalizeWhatsAppPhone,
  openCustomerWhatsApp,
} from "@/lib/whatsapp-share";

interface CustomerWhatsAppButtonProps {
  customerPhone?: string | null;
  customerName?: string | null;
  disabledReason?: string;
  compact?: boolean;
  iconOnly?: boolean;
  className?: string;
}

export function CustomerWhatsAppButton({
  customerPhone,
  customerName,
  disabledReason,
  compact = false,
  iconOnly = false,
  className,
}: CustomerWhatsAppButtonProps) {
  const { t } = useLocale();
  const toast = useToast();
  const [busy, setBusy] = useState(false);

  const normalizedPhone = disabledReason ? null : normalizeWhatsAppPhone(customerPhone);
  const tooltip =
    disabledReason ||
    (!normalizedPhone ? t.whatsappShare.noValidPhone : t.whatsappShare.attachHint);
  const label = compact ? t.whatsappShare.shareShort : t.whatsappShare.generateAndShare;
  const ariaLabel = customerName
    ? `${t.whatsappShare.generateAndShare} - ${customerName}`
    : t.whatsappShare.generateAndShare;

  const handleClick = async () => {
    if (busy || disabledReason) return;
    if (!normalizedPhone) {
      toast.error(t.whatsappShare.noValidPhone);
      return;
    }

    setBusy(true);
    try {
      const result = await openCustomerWhatsApp({ customerPhone });
      if (result.status === "invalid_phone") {
        toast.error(t.whatsappShare.noValidPhone);
      } else if (result.status === "error") {
        toast.error(t.whatsappShare.openFailedError);
      }
    } catch {
      toast.error(t.whatsappShare.openFailedError);
    } finally {
      setBusy(false);
    }
  };

  const defaultClass = compact
    ? normalizedPhone
      ? "inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100 disabled:cursor-not-allowed disabled:opacity-50"
      : "inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-2 py-1.5 text-xs font-semibold text-slate-400 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50"
    : normalizedPhone
      ? "inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50"
      : "inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-slate-100 px-3.5 py-2 text-sm font-semibold text-slate-500 hover:bg-slate-200 disabled:cursor-not-allowed disabled:opacity-50";

  return (
    <button
      type="button"
      onClick={() => void handleClick()}
      disabled={busy || Boolean(disabledReason)}
      title={tooltip}
      aria-label={ariaLabel}
      aria-disabled={busy || Boolean(disabledReason) || !normalizedPhone}
      className={className || defaultClass}
    >
      <MessageCircle className={compact ? "h-3.5 w-3.5" : "h-4 w-4"} />
      {!iconOnly && (
        <span className={compact ? "hidden xl:inline" : ""}>{label}</span>
      )}
    </button>
  );
}
