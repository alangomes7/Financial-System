import type { AddressDto } from "@/types/api";

export type AppLocale = "en" | "pt-BR";

const brlFormatter = new Intl.NumberFormat("pt-BR", {
  style: "currency",
  currency: "BRL",
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

export function formatCurrency(value: number | string | null | undefined): string {
  if (value === null || value === undefined || value === "") {
    return brlFormatter.format(0);
  }
  const num = typeof value === "string" ? Number(value) : value;
  if (Number.isNaN(num)) {
    return brlFormatter.format(0);
  }
  return brlFormatter.format(num);
}

export function onlyDigits(value: string | null | undefined): string {
  if (!value) return "";
  return value.replace(/\D/g, "");
}

export function formatCpf(value: string | null | undefined): string {
  const digits = onlyDigits(value);
  if (digits.length !== 11) return value || "—";
  return `${digits.slice(0, 3)}.${digits.slice(3, 6)}.${digits.slice(6, 9)}-${digits.slice(9, 11)}`;
}

export function formatCnpj(value: string | null | undefined): string {
  const digits = onlyDigits(value);
  if (digits.length !== 14) return value || "—";
  return `${digits.slice(0, 2)}.${digits.slice(2, 5)}.${digits.slice(5, 8)}/${digits.slice(8, 12)}-${digits.slice(12, 14)}`;
}

export function formatTaxId(value: string | null | undefined): string {
  const digits = onlyDigits(value);
  if (digits.length === 11) return formatCpf(digits);
  if (digits.length === 14) return formatCnpj(digits);
  return value || "—";
}

export function isValidCtfNumber(value: string | null | undefined): boolean {
  if (!value || !value.trim()) return false;
  const trimmed = value.trim();
  if (trimmed.length > 30) return false;
  if (!/^[0-9./\-\s]+$/.test(trimmed)) return false;
  const digits = onlyDigits(trimmed);
  if (digits.length < 4 || digits.length > 20) return false;
  return !/^0+$/.test(digits);
}

export function isValidCpf(value: string | null | undefined): boolean {
  const digits = onlyDigits(value);
  if (digits.length !== 11 || /^(\d)\1{10}$/.test(digits)) return false;
  const calcDigit = (length: number, initialWeight: number) => {
    let sum = 0;
    for (let i = 0; i < length; i++) {
      sum += Number(digits[i]) * (initialWeight - i);
    }
    const rem = sum % 11;
    return rem < 2 ? 0 : 11 - rem;
  };
  return calcDigit(9, 10) === Number(digits[9]) && calcDigit(10, 11) === Number(digits[10]);
}

export function isValidCnpj(value: string | null | undefined): boolean {
  const digits = onlyDigits(value);
  if (digits.length !== 14 || /^(\d)\1{13}$/.test(digits)) return false;
  const w1 = [5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2];
  const w2 = [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2];
  const calcDigit = (weights: number[]) => {
    let sum = 0;
    for (let i = 0; i < weights.length; i++) {
      sum += Number(digits[i]) * weights[i];
    }
    const rem = sum % 11;
    return rem < 2 ? 0 : 11 - rem;
  };
  return calcDigit(w1) === Number(digits[12]) && calcDigit(w2) === Number(digits[13]);
}

export function isValidPhone(value: string | null | undefined): boolean {
  if (!value || !value.trim()) return false;
  const trimmed = value.trim();
  if (!/^[0-9+().\-\s]+$/.test(trimmed)) return false;
  const digits = onlyDigits(trimmed);
  return digits.length >= 10 && digits.length <= 15;
}

export function isValidEmail(value: string | null | undefined): boolean {
  if (!value || !value.trim()) return false;
  const trimmed = value.trim();
  if (trimmed.length > 150) return false;
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed);
}

export function isValidPostalCode(value: string | null | undefined): boolean {
  if (!value || !value.trim()) return false;
  return onlyDigits(value).length === 8;
}

export function isValidStateCode(value: string | null | undefined): boolean {
  if (!value || !value.trim()) return false;
  return /^[A-Za-z]{2}$/.test(value.trim());
}

export function formatCompanyPrimaryDocument(
  company:
    | { cnpj?: string | null; cpf?: string | null; taxIdentifier?: string | null }
    | null
    | undefined
): string | null {
  if (!company) return null;
  const cnpjDigits = onlyDigits(company.cnpj);
  if (cnpjDigits.length === 14) {
    return `CNPJ: ${formatCnpj(cnpjDigits)}`;
  }
  const taxDigits = onlyDigits(company.taxIdentifier);
  if (taxDigits.length === 14) {
    return `CNPJ: ${formatCnpj(taxDigits)}`;
  }
  const cpfDigits = onlyDigits(company.cpf);
  if (cpfDigits.length === 11) {
    return `CPF: ${formatCpf(cpfDigits)}`;
  }
  if (taxDigits.length === 11) {
    return `CPF: ${formatCpf(taxDigits)}`;
  }
  return null;
}

export function formatCompanyPdfIdentificationLine(
  company:
    | {
        cnpj?: string | null;
        cpf?: string | null;
        taxIdentifier?: string | null;
        ctfNumber?: string | null;
      }
    | null
    | undefined
): string | null {
  if (!company) return null;
  const parts: string[] = [];
  const primary = formatCompanyPrimaryDocument(company);
  if (primary) {
    parts.push(primary);
  }
  if (isValidCtfNumber(company.ctfNumber)) {
    parts.push(`CTF: ${company.ctfNumber!.trim()}`);
  }
  return parts.length > 0 ? parts.join(" · ") : null;
}

export function formatCep(value: string | null | undefined): string {
  const digits = onlyDigits(value);
  if (digits.length !== 8) return value || "";
  return `${digits.slice(0, 5)}-${digits.slice(5, 8)}`;
}

export function formatPhone(value: string | null | undefined): string {
  if (!value) return "—";
  const digits = onlyDigits(value);
  if (digits.length === 13 && digits.startsWith("55")) {
    return `+55 (${digits.slice(2, 4)}) ${digits.slice(4, 9)}-${digits.slice(9, 13)}`;
  }
  if (digits.length === 11) {
    return `(${digits.slice(0, 2)}) ${digits.slice(2, 7)}-${digits.slice(7, 11)}`;
  }
  if (digits.length === 10) {
    return `(${digits.slice(0, 2)}) ${digits.slice(2, 6)}-${digits.slice(6, 10)}`;
  }
  return value;
}

export function formatDate(
  value: string | null | undefined,
  locale: AppLocale = "en"
): string {
  if (!value) return "—";
  const isDateOnly = /^\d{4}-\d{2}-\d{2}$/.test(value);
  const date = isDateOnly ? new Date(`${value}T12:00:00`) : new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(locale === "pt-BR" ? "pt-BR" : "en-US", {
    year: "numeric",
    month: "short",
    day: "2-digit",
  }).format(date);
}

export function formatDateTime(
  value: string | null | undefined,
  locale: AppLocale = "en"
): string {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(locale === "pt-BR" ? "pt-BR" : "en-US", {
    year: "numeric",
    month: "short",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

export function toLocalDateTimeInputValue(iso: string | null | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function toIsoInstantFromLocalInput(localValue: string | null | undefined): string | null {
  if (!localValue || !localValue.trim()) return null;
  const date = new Date(localValue);
  if (Number.isNaN(date.getTime())) return null;
  return date.toISOString();
}

export function cleanAddressDto(address: AddressDto | null | undefined): AddressDto | null {
  if (!address) return null;
  const trimmed: AddressDto = {
    postalCode: address.postalCode?.trim() || null,
    street: address.street?.trim() || null,
    number: address.number?.trim() || null,
    complement: address.complement?.trim() || null,
    neighborhood: address.neighborhood?.trim() || null,
    city: address.city?.trim() || null,
    state: address.state?.trim() ? address.state.trim().toUpperCase() : null,
  };
  const hasAny = Object.values(trimmed).some((v) => v !== null && v !== "");
  return hasAny ? trimmed : null;
}

export function formatAddressLine(address: AddressDto | null | undefined): string {
  if (!address) return "—";
  const parts = [
    [address.street, address.number].filter(Boolean).join(", "),
    address.complement,
    address.neighborhood,
    [address.city, address.state].filter(Boolean).join("/"),
    address.postalCode ? formatCep(address.postalCode) : null,
  ].filter((p) => Boolean(p && String(p).trim()));
  return parts.length > 0 ? parts.join(" · ") : "—";
}

export function formatFileSize(bytes: number | null | undefined): string {
  if (!bytes || bytes <= 0) return "0 B";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function getMonthShortName(monthIndex1Based: number, locale: AppLocale): string {
  const d = new Date(2026, monthIndex1Based - 1, 15);
  return new Intl.DateTimeFormat(locale === "pt-BR" ? "pt-BR" : "en-US", {
    month: "short",
  }).format(d);
}

export function formatReferenceNumber(
  sequentialNumber?: number | null,
  fallbackId?: string | null
): string {
  if (sequentialNumber != null && sequentialNumber > 0) {
    return `#${String(sequentialNumber).padStart(3, "0")}`;
  }
  if (fallbackId) {
    return `#${fallbackId.slice(0, 8).toUpperCase()}`;
  }
  return "#—";
}

export function formatSaleInstallmentLabel(
  opts: {
    saleNumber?: number | null;
    saleId?: string | null;
    installmentNumber?: number | null;
    totalInstallments?: number | null;
  },
  locale: AppLocale = "pt-BR"
): string {
  const saleWord = locale === "pt-BR" ? "Venda" : "Sale";
  const instWord = locale === "pt-BR" ? "Parcela" : "Installment";
  const saleRef = `${saleWord} ${formatReferenceNumber(opts.saleNumber, opts.saleId)}`;
  if (opts.installmentNumber == null) {
    return saleRef;
  }
  const totalPart =
    opts.totalInstallments != null && opts.totalInstallments > 0
      ? `/${opts.totalInstallments}`
      : "";
  return `${saleRef} — ${instWord} ${opts.installmentNumber}${totalPart}`;
}

export function formatReservationInstallmentLabel(
  opts: {
    reservationNumber?: number | null;
    reservationId?: string | null;
    installmentNumber?: number | null;
    totalInstallments?: number | null;
  },
  locale: AppLocale = "pt-BR"
): string {
  const resWord = locale === "pt-BR" ? "Reserva" : "Reservation";
  const instWord = locale === "pt-BR" ? "Parcela" : "Installment";
  const resRef = `${resWord} ${formatReferenceNumber(opts.reservationNumber, opts.reservationId)}`;
  if (opts.installmentNumber == null) {
    return resRef;
  }
  const totalPart =
    opts.totalInstallments != null && opts.totalInstallments > 0
      ? `/${opts.totalInstallments}`
      : "";
  return `${resRef} — ${instWord} ${opts.installmentNumber}${totalPart}`;
}

export function formatSalePaymentLabel(
  opts: {
    saleNumber?: number | null;
    saleId?: string | null;
    paymentNumber?: number | null;
    expectedPayments?: number | null;
  },
  locale: AppLocale = "pt-BR"
): string {
  const saleWord = locale === "pt-BR" ? "Venda" : "Sale";
  const payWord = locale === "pt-BR" ? "Pagamento" : "Payment";
  const saleRef = `${saleWord} ${formatReferenceNumber(opts.saleNumber, opts.saleId)}`;
  if (opts.paymentNumber == null) {
    return saleRef;
  }
  const totalPart =
    opts.expectedPayments != null && opts.expectedPayments > 0
      ? `/${opts.expectedPayments}`
      : "";
  return `${saleRef} — ${payWord} ${opts.paymentNumber}${totalPart}`;
}

export function formatReservationPaymentLabel(
  opts: {
    reservationNumber?: number | null;
    reservationId?: string | null;
    paymentNumber?: number | null;
    expectedPayments?: number | null;
  },
  locale: AppLocale = "pt-BR"
): string {
  const resWord = locale === "pt-BR" ? "Reserva" : "Reservation";
  const payWord = locale === "pt-BR" ? "Pagamento" : "Payment";
  const resRef = `${resWord} ${formatReferenceNumber(opts.reservationNumber, opts.reservationId)}`;
  if (opts.paymentNumber == null) {
    return resRef;
  }
  const totalPart =
    opts.expectedPayments != null && opts.expectedPayments > 0
      ? `/${opts.expectedPayments}`
      : "";
  return `${resRef} — ${payWord} ${opts.paymentNumber}${totalPart}`;
}

export function isSalleRecord(record: {
  status?: string | null;
  origin?: string | null;
}): boolean {
  return (
    record.status === "SALLE" ||
    record.origin === "SALLE"
  );
}

export function isDirectSalleRecord(record: { origin?: string | null }): boolean {
  return record.origin === "SALLE";
}
