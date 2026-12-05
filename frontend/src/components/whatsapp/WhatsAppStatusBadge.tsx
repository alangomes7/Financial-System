"use client";

import React from "react";
import {
  WhatsAppIntegrationStatus,
  whatsappIntegrationStatusBadgeClass,
  whatsappIntegrationStatusLabel,
  WhatsAppMessageStatus,
  whatsappMessageStatusBadgeClass,
  whatsappMessageStatusLabel,
} from "@/lib/whatsapp";

type WhatsAppStatusBadgeProps =
  | {
      kind?: "message";
      status: WhatsAppMessageStatus;
      className?: string;
    }
  | {
      kind: "integration";
      status: WhatsAppIntegrationStatus;
      className?: string;
    };

export function WhatsAppStatusBadge(props: WhatsAppStatusBadgeProps) {
  if (props.kind === "integration") {
    return (
      <span
        className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium ${whatsappIntegrationStatusBadgeClass(props.status)} ${props.className ?? ""}`}
      >
        {whatsappIntegrationStatusLabel(props.status)}
      </span>
    );
  }

  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium ${whatsappMessageStatusBadgeClass(props.status)} ${props.className ?? ""}`}
    >
      {whatsappMessageStatusLabel(props.status)}
    </span>
  );
}
