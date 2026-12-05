import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./products";
import { ReceivableStatus, SaleStatus } from "./sales";

export type NotificationChannel = "EMAIL" | "WHATSAPP";

export type ReminderStatus =
  | "DRAFT"
  | "PENDING"
  | "SENDING"
  | "SENT"
  | "DELIVERED"
  | "READ"
  | "FAILED"
  | "CANCELLED";

export interface ReminderAttachment {
  id: string;
  reminderId: string;
  originalFilename: string;
  contentType: string;
  fileSize: number;
  whatsappMediaId: string | null;
  whatsappMessageId: string | null;
  uploadedBy: string | null;
  createdAt: string;
}

export interface ReminderDeliveryAttempt {
  id: string;
  attemptedAt: string;
  status: ReminderStatus;
  attemptNumber: number;
  providerMessageId: string | null;
  providerResponse: string | null;
  failureReason: string | null;
}

export interface Reminder {
  id: string;
  saleId: string;
  receivableId: string | null;
  installmentNumber: number | null;
  installmentCount: number | null;
  installmentDueDate: string | null;
  customerId: string;
  customerName: string;
  recipientPhone: string | null;
  channel: NotificationChannel;
  status: ReminderStatus;
  messageContent: string | null;
  scheduledAt: string;
  sentAt: string | null;
  attemptCount: number;
  nextAttemptAt: string | null;
  providerMessageId: string | null;
  lastError: string | null;
  deduplicationKey: string;
  attachments: ReminderAttachment[];
  deliveryAttempts: ReminderDeliveryAttempt[];
  createdAt: string;
  updatedAt: string | null;
}

export interface ReminderInstallmentOption {
  id: string;
  installmentNumber: number;
  installmentCount: number;
  dueDate: string;
  originalAmount: string;
  allocatedAmount: string;
  outstandingAmount: string;
  status: ReceivableStatus;
  overdue: boolean;
}

export interface ReminderComposeContext {
  customerId: string;
  customerName: string;
  customerPhone: string | null;
  normalizedWhatsAppPhone: string | null;
  companyName: string;
  saleId: string;
  saleDate: string;
  saleTotalAmount: string;
  saleAllocatedAmount: string;
  saleOutstandingAmount: string;
  saleStatus: SaleStatus;
  receivableId: string | null;
  installmentNumber: number | null;
  installmentCount: number | null;
  installmentAmount: string | null;
  installmentPaidAmount: string | null;
  installmentOutstandingAmount: string | null;
  installmentDueDate: string | null;
  openInstallments: ReminderInstallmentOption[];
  suggestedMessage: string;
  whatsappConfigured: boolean;
  maxAttachmentSizeBytes: number;
  maxAttachmentsPerReminder: number;
}

export interface ReminderConfig {
  whatsappConfigured: boolean;
  maxAttachmentSizeBytes: number;
  maxAttachmentsPerReminder: number;
  allowedContentTypes: string[];
}

export interface FetchRemindersParams {
  customerId?: string;
  saleId?: string;
  receivableId?: string;
  channel?: NotificationChannel;
  status?: ReminderStatus;
  search?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface SendWhatsAppReminderPayload {
  saleId: string;
  receivableId?: string | null;
  message: string;
  sendNow?: boolean;
  files: File[];
}

export const ALLOWED_REMINDER_MIME_TYPES = new Set([
  "application/pdf",
  "image/jpeg",
  "image/jpg",
  "image/png",
]);

const ALLOWED_REMINDER_EXTENSIONS = [".pdf", ".jpg", ".jpeg", ".png"];

export const DEFAULT_MAX_ATTACHMENT_SIZE_BYTES = 5 * 1024 * 1024;
export const DEFAULT_MAX_ATTACHMENTS_PER_REMINDER = 10;

async function handleResponse<T>(response: Response, fallbackMessage: string): Promise<T> {
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // Non-JSON error bodies fall back to status message.
    }
    const message = payload?.message || `${fallbackMessage} (HTTP ${response.status})`;
    throw new AuthError(message, response.status, payload);
  }
  return (await response.json()) as T;
}

function authHeaders(token: string, includeAccept = true): HeadersInit {
  const headers: Record<string, string> = {
    Authorization: `Bearer ${token}`,
  };
  if (includeAccept) {
    headers.Accept = "application/json";
  }
  return headers;
}

export function reminderStatusLabel(status: ReminderStatus): string {
  switch (status) {
    case "DRAFT":
      return "Rascunho";
    case "PENDING":
      return "Pendente";
    case "SENDING":
      return "Enviando";
    case "SENT":
      return "Enviado";
    case "DELIVERED":
      return "Entregue";
    case "READ":
      return "Lido";
    case "FAILED":
      return "Falhou";
    case "CANCELLED":
      return "Cancelado";
    default:
      return status;
  }
}

export function reminderStatusBadgeClass(status: ReminderStatus): string {
  switch (status) {
    case "SENT":
      return "bg-blue-50 text-blue-700";
    case "DELIVERED":
      return "bg-emerald-50 text-emerald-700";
    case "READ":
      return "bg-teal-50 text-teal-800";
    case "FAILED":
      return "bg-red-50 text-red-700";
    case "DRAFT":
      return "bg-zinc-100 text-zinc-700";
    case "PENDING":
    case "SENDING":
      return "bg-amber-50 text-amber-800";
    case "CANCELLED":
      return "bg-zinc-100 text-zinc-500";
    default:
      return "bg-zinc-100 text-zinc-700";
  }
}

export function buildSuggestedReminderMessage(params: {
  customerName: string;
  amount: string | number;
  dueDate: string | null | undefined;
  companyName: string;
}): string {
  const num = Number(params.amount ?? 0);
  const formattedAmount = (Number.isNaN(num) ? 0 : num).toLocaleString("pt-BR", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
  let formattedDate = "—";
  if (params.dueDate) {
    const parts = params.dueDate.split("-");
    formattedDate = parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : params.dueDate;
  }
  const customer = params.customerName?.trim() || "Cliente";
  const company = params.companyName?.trim() || "Nossa Empresa";
  return [
    `Olá, ${customer}!`,
    "",
    "Passando para lembrar que existe um pagamento pendente referente à sua compra.",
    "",
    `Valor pendente: R$ ${formattedAmount}`,
    `Vencimento: ${formattedDate}`,
    "",
    "Caso já tenha realizado o pagamento, por favor, desconsidere esta mensagem.",
    "",
    "Estamos à disposição!",
    "",
    company,
  ].join("\n");
}

export function validateReminderAttachmentFile(
  file: Pick<File, "name" | "type" | "size">,
  maxSizeBytes: number = DEFAULT_MAX_ATTACHMENT_SIZE_BYTES,
): string | null {
  if (!file.name || file.size <= 0) {
    return `O arquivo "${file.name || "sem nome"}" está vazio.`;
  }
  if (file.size > maxSizeBytes) {
    const maxMb = (maxSizeBytes / (1024 * 1024)).toFixed(0);
    return `O arquivo "${file.name}" excede o limite de ${maxMb} MB.`;
  }
  const lowerName = file.name.toLowerCase();
  const hasAllowedExt = ALLOWED_REMINDER_EXTENSIONS.some((ext) => lowerName.endsWith(ext));
  const mime = (file.type || "").toLowerCase();
  const hasAllowedMime = mime === "" || ALLOWED_REMINDER_MIME_TYPES.has(mime);
  if (!hasAllowedExt || !hasAllowedMime) {
    return `Formato inválido em "${file.name}". Utilize apenas PDF, JPG, JPEG ou PNG.`;
  }
  return null;
}

export async function fetchReminderConfig(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<ReminderConfig> {
  const response = await authorizedFetch(
    `${baseUrl}/reminders/config`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<ReminderConfig>(response, "Falha ao consultar configuração de lembretes");
}

export async function fetchReminderComposeContext(
  token: string,
  saleId: string,
  receivableId?: string | null,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<ReminderComposeContext> {
  const query = new URLSearchParams({ saleId });
  if (receivableId) {
    query.set("receivableId", receivableId);
  }
  const response = await authorizedFetch(
    `${baseUrl}/reminders/compose?${query.toString()}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<ReminderComposeContext>(
    response,
    "Falha ao preparar dados do lembrete",
  );
}

export async function fetchReminders(
  token: string,
  params: FetchRemindersParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<Reminder>> {
  const query = new URLSearchParams();
  if (params.customerId) query.set("customerId", params.customerId);
  if (params.saleId) query.set("saleId", params.saleId);
  if (params.receivableId) query.set("receivableId", params.receivableId);
  if (params.channel) query.set("channel", params.channel);
  if (params.status) query.set("status", params.status);
  if (params.search?.trim()) query.set("search", params.search.trim());
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const qs = query.toString();
  const response = await authorizedFetch(
    `${baseUrl}/reminders${qs ? `?${qs}` : ""}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<Reminder>>(response, "Falha ao carregar histórico de lembretes");
}

export async function fetchReminderById(
  token: string,
  id: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Reminder> {
  const response = await authorizedFetch(
    `${baseUrl}/reminders/${id}`,
    {
      headers: authHeaders(token),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Reminder>(response, "Falha ao carregar detalhes do lembrete");
}

export async function sendWhatsAppReminder(
  token: string,
  payload: SendWhatsAppReminderPayload,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Reminder> {
  const formData = new FormData();
  formData.append("saleId", payload.saleId);
  if (payload.receivableId) {
    formData.append("receivableId", payload.receivableId);
  }
  formData.append("message", payload.message);
  formData.append("sendNow", String(payload.sendNow ?? true));
  for (const file of payload.files) {
    formData.append("files", file);
  }

  const response = await authorizedFetch(
    `${baseUrl}/reminders/whatsapp`,
    {
      method: "POST",
      headers: authHeaders(token),
      body: formData,
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Reminder>(response, "Falha ao registrar lembrete via WhatsApp");
}

export async function sendExistingReminder(
  token: string,
  reminderId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Reminder> {
  const response = await authorizedFetch(
    `${baseUrl}/reminders/${reminderId}/send`,
    {
      method: "POST",
      headers: authHeaders(token),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<Reminder>(response, "Falha ao reenviar lembrete via WhatsApp");
}

export async function downloadReminderAttachment(
  token: string,
  reminderId: string,
  attachmentId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Blob> {
  const response = await authorizedFetch(
    `${baseUrl}/reminders/${reminderId}/attachments/${attachmentId}/download`,
    {
      method: "GET",
      headers: authHeaders(token, false),
      cache: "no-store",
    },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore
    }
    throw new AuthError(
      payload?.message || `Falha ao baixar anexo (HTTP ${response.status})`,
      response.status,
      payload,
    );
  }
  return await response.blob();
}

export async function deleteReminderAttachment(
  token: string,
  reminderId: string,
  attachmentId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<void> {
  const response = await authorizedFetch(
    `${baseUrl}/reminders/${reminderId}/attachments/${attachmentId}`,
    {
      method: "DELETE",
      headers: authHeaders(token),
    },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore
    }
    throw new AuthError(
      payload?.message || `Falha ao remover anexo (HTTP ${response.status})`,
      response.status,
      payload,
    );
  }
}
