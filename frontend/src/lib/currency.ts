/**
 * Brazilian Real (BRL / pt-BR) currency helpers using exact integer cents.
 * Avoids JavaScript floating-point arithmetic for all financial calculations.
 */

const THOUSANDS_RE = /\B(?=(\d{3})+(?!\d))/g;

function groupThousands(intDigits: string): string {
  const normalized = intDigits.replace(/^0+(?=\d)/, "") || "0";
  return normalized.replace(THOUSANDS_RE, ".");
}

/**
 * Converts a decimal number or numeric string (e.g. 1500.5, "1500.50") into exact integer cents.
 * Uses string parsing so 19.99 * 100 float inaccuracies never occur.
 */
export function decimalToCents(value: number | string | null | undefined): number {
  if (value === null || value === undefined || value === "") return 0;
  const raw = typeof value === "number" ? (Number.isFinite(value) ? String(value) : "") : value.trim();
  if (!raw) return 0;

  const isNeg = raw.startsWith("-");
  const unsigned = raw.replace(/^[+-]/, "");
  const [intPart = "0", fracPart = ""] = unsigned.split(".");
  const cleanInt = intPart.replace(/\D/g, "") || "0";
  const cleanFrac = fracPart.replace(/\D/g, "");
  const paddedFrac = (cleanFrac + "00").slice(0, 2);
  let cents = Number.parseInt(cleanInt, 10) * 100 + Number.parseInt(paddedFrac, 10);

  // Half-up rounding for any extra digits beyond 2 decimal places
  if (cleanFrac.length > 2 && Number(cleanFrac[2]) >= 5) {
    cents += 1;
  }

  return isNeg ? -cents : cents;
}

/**
 * Converts exact integer cents to a JSON/API numeric value (e.g. 150050 -> 1500.5).
 */
export function centsToApiNumber(cents: number): number {
  return Number(centsToDecimalString(cents));
}

/**
 * Converts exact integer cents to canonical dot-decimal string (e.g. 150050 -> "1500.50").
 */
export function centsToDecimalString(cents: number): string {
  const safe = Number.isFinite(cents) ? Math.trunc(cents) : 0;
  const isNeg = safe < 0;
  const abs = Math.abs(safe);
  const reais = Math.floor(abs / 100);
  const centavos = String(abs % 100).padStart(2, "0");
  return `${isNeg ? "-" : ""}${reais}.${centavos}`;
}

/**
 * Formats exact integer cents as Brazilian Real display string:
 * 10000 -> "R$ 100,00"
 * 100000 -> "R$ 1.000,00"
 * 1000000 -> "R$ 10.000,00"
 * 150050 -> "R$ 1.500,50"
 */
export function formatBrlFromCents(cents: number): string {
  const safe = Number.isFinite(cents) ? Math.trunc(cents) : 0;
  const isNeg = safe < 0;
  const abs = Math.abs(safe);
  const reais = String(Math.floor(abs / 100));
  const centavos = String(abs % 100).padStart(2, "0");
  return `${isNeg ? "-" : ""}R$ ${groupThousands(reais)},${centavos}`;
}

/**
 * Formats raw digit strings as BRL cents (calculator-style / ATM masking):
 * "150050" -> "R$ 1.500,50"
 */
export function formatBrlFromDigits(rawDigits: string): string {
  const digits = (rawDigits || "").replace(/\D/g, "");
  if (!digits) return "";
  const cents = Number.parseInt(digits, 10);
  if (!Number.isSafeInteger(cents)) return "";
  return formatBrlFromCents(cents);
}

/**
 * Parses a BRL formatted or user-typed string into exact integer cents.
 *
 * Rules to avoid ambiguity between hundreds and thousands:
 * - If `,` is present: `.` is strictly a thousands separator and `,` is the decimal separator.
 *   ("R$ 1.500,50" -> 150050, "100,5" -> 10050, ",50" -> 50)
 * - If `,` is NOT present:
 *   - Plain integers represent whole Reais ("100" -> 10000, "1000" -> 100000, "10000" -> 1000000).
 *   - Dots matching Brazilian thousands grouping (1–3 digits then groups of 3, e.g. "1.000", "10.000", "1.500.000")
 *     are treated strictly as thousands separators.
 *   - Otherwise invalid dot usage returns null (except when `allowCanonicalDotDecimal` is true for internal values).
 */
export function parseBrlToCents(
  raw: string | null | undefined,
  options?: { allowNegative?: boolean; allowCanonicalDotDecimal?: boolean }
): number | null {
  if (!raw) return null;
  let cleaned = raw.replace(/R\$/gi, "").replace(/[\s\u00A0]/g, "");
  if (!cleaned) return null;

  const isNeg = cleaned.startsWith("-");
  if (isNeg) {
    if (!options?.allowNegative) return null;
    cleaned = cleaned.slice(1);
  }
  if (cleaned.startsWith("+")) {
    cleaned = cleaned.slice(1);
  }
  if (!cleaned) return null;

  let intDigits = "";
  let fracDigits = "";

  if (cleaned.includes(",")) {
    const commaIdx = cleaned.indexOf(",");
    if (cleaned.indexOf(",", commaIdx + 1) !== -1) {
      return null;
    }
    const left = cleaned.slice(0, commaIdx).replace(/\./g, "");
    const right = cleaned.slice(commaIdx + 1);
    if (!/^\d*$/.test(left) || !/^\d*$/.test(right)) return null;
    intDigits = left || "0";
    fracDigits = right.slice(0, 2);
  } else if (cleaned.includes(".")) {
    if (/^\d{1,3}(\.\d{3})+$/.test(cleaned)) {
      intDigits = cleaned.replace(/\./g, "");
      fracDigits = "";
    } else if (options?.allowCanonicalDotDecimal && /^\d+\.\d{1,2}$/.test(cleaned)) {
      const [l, r] = cleaned.split(".");
      intDigits = l;
      fracDigits = r;
    } else {
      const stripped = cleaned.replace(/\./g, "");
      if (!/^\d+$/.test(stripped)) return null;
      intDigits = stripped;
      fracDigits = "";
    }
  } else {
    if (!/^\d+$/.test(cleaned)) return null;
    intDigits = cleaned;
    fracDigits = "";
  }

  const paddedFrac = (fracDigits + "00").slice(0, 2);
  const intVal = Number.parseInt(intDigits, 10);
  const fracVal = Number.parseInt(paddedFrac, 10);
  if (!Number.isSafeInteger(intVal) || !Number.isSafeInteger(fracVal)) return null;

  const total = intVal * 100 + fracVal;
  if (!Number.isSafeInteger(total)) return null;
  return isNeg ? -total : total;
}

/**
 * Converts a BRL display/input string directly into a JSON/API numeric value without float drift.
 */
export function parseBrlToApiNumber(raw: string | null | undefined): number | null {
  const cents = parseBrlToCents(raw);
  return cents === null ? null : centsToApiNumber(cents);
}

/**
 * Live typing mask for BRL currency input fields.
 * - Preserves digits and at most one decimal comma with up to 2 decimal digits.
 * - Dynamically formats thousands separators with `.`.
 * - Prefixes `"R$ "` when non-empty.
 */
export function maskBrlInput(raw: string): string {
  if (!raw) return "";
  const stripped = raw.replace(/R\$/gi, "").replace(/[^\d,]/g, "");
  if (!stripped) return "";

  const commaIdx = stripped.indexOf(",");
  if (commaIdx !== -1) {
    const rawInt = stripped.slice(0, commaIdx);
    const rawFrac = stripped.slice(commaIdx + 1).replace(/,/g, "").slice(0, 2);
    const groupedInt = groupThousands(rawInt || "0");
    return `R$ ${groupedInt},${rawFrac}`;
  }

  return `R$ ${groupThousands(stripped)}`;
}

/**
 * Formats an input string on blur to full `"R$ X.XXX,XX"` form.
 */
export function formatBrlInputOnBlur(raw: string): string {
  const cents = parseBrlToCents(raw);
  if (cents === null) return "";
  return formatBrlFromCents(cents);
}
