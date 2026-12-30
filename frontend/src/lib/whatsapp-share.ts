interface TauriWindow extends Window {
  __TAURI__?: {
    core?: {
      invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
    };
  };
  __TAURI_INTERNALS__?: {
    invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
  };
}

export type OpenWhatsAppResult =
  | { status: "opened" }
  | { status: "ignored_duplicate" }
  | { status: "error"; message: string };

export interface WhatsAppOpenAdapter {
  isDesktop?: () => boolean;
  openDesktopUrl?: (url: string) => Promise<void>;
  openBrowserUrl?: (url: string) => void;
  now?: () => number;
  logError?: (message: string, detail?: string) => void;
}

export interface OpenWhatsAppUrlOptions {
  adapter?: WhatsAppOpenAdapter;
  cooldownMs?: number;
}

const DEFAULT_OPEN_COOLDOWN_MS = 1500;
const ALLOWED_PHONE_CHARS = /^[0-9+().\-\s]+$/;
const VALID_WHATSAPP_URL = /^https:\/\/wa\.me\/\d{10,15}(?:\?text=[^\s]*)?$/;

let openInFlight = false;
let lastOpenedAt = 0;

function getTauriInvoke():
  | (<T>(cmd: string, args?: Record<string, unknown>) => Promise<T>)
  | null {
  if (typeof window === "undefined") return null;
  const w = window as TauriWindow;
  return w.__TAURI__?.core?.invoke ?? w.__TAURI_INTERNALS__?.invoke ?? null;
}

function defaultLogError(message: string, detail?: string): void {
  if (typeof console === "undefined" || typeof console.error !== "function") return;
  if (detail) {
    console.error(message, detail);
  } else {
    console.error(message);
  }
}

function formatErrorSummary(err: unknown): string {
  if (err instanceof Error && err.message.trim()) {
    return err.message.trim();
  }
  if (typeof err === "string" && err.trim()) {
    return err.trim();
  }
  return "Unknown error";
}

function redactWhatsAppUrlError(detail: string): string {
  // Never leak full wa.me URLs, phone numbers, or message text into technical logs.
  return detail.replace(/https?:\/\/\S+/gi, "<redacted-url>");
}

export function resetWhatsAppOpenGuard(): void {
  openInFlight = false;
  lastOpenedAt = 0;
}

export function normalizeWhatsAppPhone(raw: string | null | undefined): string | null {
  if (!raw || !raw.trim()) return null;
  const trimmed = raw.trim();
  if (!ALLOWED_PHONE_CHARS.test(trimmed)) return null;

  const hasInternationalPrefix = trimmed.startsWith("+") || trimmed.startsWith("00");
  let digits = trimmed.replace(/\D/g, "").replace(/^0+/, "");
  if (!digits) return null;

  if (!hasInternationalPrefix && (digits.length === 10 || digits.length === 11)) {
    digits = `55${digits}`;
  }
  if (digits.length < 10 || digits.length > 15) {
    return null;
  }
  return digits;
}

export function buildWhatsAppBlankUrl(
  phone: string | null | undefined
): string | null {
  const normalized = normalizeWhatsAppPhone(phone);
  if (!normalized) return null;
  return `https://wa.me/${normalized}`;
}

export function buildWhatsAppShareUrl(
  phone: string | null | undefined,
  message: string
): string | null {
  const normalized = normalizeWhatsAppPhone(phone);
  if (!normalized) return null;
  const encoded = encodeURIComponent(message.trim());
  return `https://wa.me/${normalized}?text=${encoded}`;
}

export function isValidWhatsAppShareUrl(url: string): boolean {
  if (!url || typeof url !== "string") return false;
  const trimmed = url.trim();
  if (trimmed !== url) return false;
  if (/[\x00-\x1f\x7f\s]/.test(trimmed)) return false;
  return VALID_WHATSAPP_URL.test(trimmed);
}

export async function openWhatsAppUrl(
  url: string,
  options?: OpenWhatsAppUrlOptions
): Promise<OpenWhatsAppResult> {
  const adapter = options?.adapter;
  const cooldownMs = options?.cooldownMs ?? DEFAULT_OPEN_COOLDOWN_MS;
  const now = adapter?.now ?? (() => Date.now());
  const logError = adapter?.logError ?? defaultLogError;

  if (!isValidWhatsAppShareUrl(url)) {
    logError("[whatsapp-share] Refused to open invalid WhatsApp URL.");
    return { status: "error", message: "Invalid WhatsApp URL." };
  }

  const timestamp = now();
  if (openInFlight || (lastOpenedAt > 0 && timestamp - lastOpenedAt < cooldownMs)) {
    return { status: "ignored_duplicate" };
  }

  const tauriInvoke = getTauriInvoke();
  const isDesktop = adapter?.isDesktop ? adapter.isDesktop() : Boolean(tauriInvoke);

  openInFlight = true;
  try {
    if (isDesktop) {
      const openDesktopUrl =
        adapter?.openDesktopUrl ??
        ((targetUrl: string) => {
          if (!tauriInvoke) {
            throw new Error("Tauri IPC bridge is unavailable.");
          }
          return tauriInvoke<void>("open_external_url", { url: targetUrl });
        });
      await openDesktopUrl(url);
      lastOpenedAt = now();
      return { status: "opened" };
    }

    const openBrowserUrl =
      adapter?.openBrowserUrl ??
      ((targetUrl: string) => {
        if (typeof window === "undefined") {
          throw new Error("Browser window is unavailable.");
        }
        // With `noopener,noreferrer`, window.open returns null even on success per the HTML spec.
        window.open(targetUrl, "_blank", "noopener,noreferrer");
      });

    openBrowserUrl(url);
    lastOpenedAt = now();
    return { status: "opened" };
  } catch (err) {
    const safeDetail = redactWhatsAppUrlError(formatErrorSummary(err));
    const context = isDesktop ? "desktop runtime" : "browser";
    logError(`[whatsapp-share] Failed to open WhatsApp via ${context}:`, safeDetail);
    return {
      status: "error",
      message: "Unable to open WhatsApp.",
    };
  } finally {
    openInFlight = false;
  }
}

export function formatProductNamesForMessage(
  items: Array<{ productName?: string | null }> | null | undefined,
  conjunction = "e"
): string {
  if (!items || items.length === 0) return "";
  const seen = new Set<string>();
  const names: string[] = [];
  for (const item of items) {
    const trimmed = item?.productName?.trim();
    if (!trimmed) continue;
    const key = trimmed.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    names.push(trimmed);
  }
  if (names.length === 0) return "";
  if (names.length === 1) return names[0];
  if (names.length === 2) return `${names[0]} ${conjunction} ${names[1]}`;
  return `${names.slice(0, -1).join(", ")} ${conjunction} ${names[names.length - 1]}`;
}

export function buildWhatsAppDocumentMessage(params: {
  templateWithProducts: string;
  templateWithoutProducts: string;
  customerName: string;
  products: string;
  ref: string;
  fileName: string;
}): string {
  const template = params.products.trim()
    ? params.templateWithProducts
    : params.templateWithoutProducts;
  const values: Record<string, string> = {
    name: params.customerName,
    products: params.products.trim(),
    ref: params.ref,
    file: params.fileName,
  };
  return template.replace(/\{(\w+)\}/g, (_, key: string) => values[key] ?? "");
}

export interface OpenCustomerWhatsAppParams {
  customerPhone: string | null | undefined;
  openOptions?: OpenWhatsAppUrlOptions;
}

export type OpenCustomerWhatsAppResult =
  | { status: "invalid_phone" }
  | {
      status: "opened" | "ignored_duplicate" | "error";
      phone: string;
      whatsappUrl: string;
      errorMessage?: string;
    };

export async function openCustomerWhatsApp(
  params: OpenCustomerWhatsAppParams
): Promise<OpenCustomerWhatsAppResult> {
  const phone = normalizeWhatsAppPhone(params.customerPhone);
  if (!phone) {
    return { status: "invalid_phone" };
  }

  const whatsappUrl = `https://wa.me/${phone}`;

  const openResult = await openWhatsAppUrl(whatsappUrl, params.openOptions);
  if (openResult.status === "error") {
    return {
      status: "error",
      phone,
      whatsappUrl,
      errorMessage: openResult.message,
    };
  }

  return {
    status: openResult.status,
    phone,
    whatsappUrl,
  };
}
