export const MIN_PAYMENT_DAY = 1;
export const MAX_PAYMENT_DAY = 28;

export interface PreviewInstallmentItem {
  number: number;
  dueDate: string;
  amount: number;
}

export function isValidPaymentDay(day: number): boolean {
  return Number.isInteger(day) && day >= MIN_PAYMENT_DAY && day <= MAX_PAYMENT_DAY;
}

export function clampPaymentDay(day: number): number {
  if (!Number.isFinite(day)) return MIN_PAYMENT_DAY;
  return Math.max(MIN_PAYMENT_DAY, Math.min(MAX_PAYMENT_DAY, Math.trunc(day)));
}

function pad2(value: number): string {
  return String(value).padStart(2, "0");
}

function parseIsoDateParts(
  dateStr: string
): { year: number; month: number; day: number } | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec((dateStr || "").trim());
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  const check = new Date(Date.UTC(year, month - 1, day));
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() + 1 !== month ||
    check.getUTCDate() !== day
  ) {
    return null;
  }
  return { year, month, day };
}

export function getDefaultFirstDueDate(now: Date = new Date()): string {
  const day = clampPaymentDay(now.getDate());
  return `${now.getFullYear()}-${pad2(now.getMonth() + 1)}-${pad2(day)}`;
}

export function extractDayOfMonth(dateStr: string): number | null {
  const parts = parseIsoDateParts(dateStr);
  return parts ? parts.day : null;
}

export function applyPaymentDayToDateString(dateStr: string, paymentDay: number): string {
  const parts = parseIsoDateParts(dateStr);
  if (!parts) return getDefaultFirstDueDate();
  const safeDay = clampPaymentDay(paymentDay);
  return `${parts.year}-${pad2(parts.month)}-${pad2(safeDay)}`;
}

/**
 * Computes monthly due date matching backend Java LocalDate rules:
 * - offsetMonths === 0 returns firstDueDate directly
 * - offsetMonths >= 1 advances month-by-month using the fixed paymentDay (1..28)
 */
export function calculateMonthlyDueDate(
  firstDueDate: string,
  offsetMonths: number,
  paymentDay: number
): string {
  const parts = parseIsoDateParts(firstDueDate);
  if (!parts) return firstDueDate;
  if (offsetMonths <= 0) return firstDueDate;

  const safeDay = clampPaymentDay(paymentDay);
  const zeroBasedMonth = parts.month - 1 + offsetMonths;
  const targetYear = parts.year + Math.floor(zeroBasedMonth / 12);
  const targetMonth = (((zeroBasedMonth % 12) + 12) % 12) + 1;
  return `${targetYear}-${pad2(targetMonth)}-${pad2(safeDay)}`;
}

export function generateInstallmentSchedulePreview(
  totalAmount: number,
  installmentCount: number,
  firstDueDate: string,
  paymentDay: number
): PreviewInstallmentItem[] {
  const count = Math.max(1, Math.min(120, Math.trunc(installmentCount || 1)));
  const totalCents = Math.max(0, Math.round((Number(totalAmount) || 0) * 100));
  const baseCents = Math.floor(totalCents / count);
  const remainder = totalCents - baseCents * count;
  const effectiveDay = clampPaymentDay(paymentDay);

  return Array.from({ length: count }).map((_, idx) => {
    const cents = idx < remainder ? baseCents + 1 : baseCents;
    return {
      number: idx + 1,
      dueDate: calculateMonthlyDueDate(firstDueDate, idx, effectiveDay),
      amount: cents / 100,
    };
  });
}
