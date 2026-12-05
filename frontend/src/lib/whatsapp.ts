import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./products";
import { Sale } from "./sales";

export type WhatsAppIntegrationStatus = "CONNECTED" | "DISCONNECTED" | "ERROR";
export type WhatsAppSetupConnectionStatus =
  | "CONNECTED"
  | "NOT_CONNECTED"
  | "DISCONNECTED"
  | "ERROR";
export type WhatsAppMessageType = "TEXT" | "DOCUMENT" | "IMAGE" | "TEMPLATE";
export type WhatsAppMessageStatus =
  | "QUEUED"
  | "RETRYING"
  | "SENT"
  | "DELIVERED"
  | "READ"
  | "FAILED";
export type WhatsAppMessagePurpose =
  | "GENERAL"
  | "SALES_STATEMENT"
  | "PAYMENT_REMINDER"
  | "PAYMENT_CONFIRMATION"
  | "TEST";
export type WhatsAppTemplateStatus = "PENDING" | "APPROVED" | "REJECTED" | "PAUSED";

export interface WhatsAppMessagingCapabilities {
  textMessages: boolean;
  pdfDocuments: boolean;
  images: boolean;
  approvedTemplates: boolean;
  approvedTemplateCount: number;
}

export interface WhatsAppSetupStatus {
  platformConfigured: boolean;
  embeddedSignupEnabled: boolean;
  companyConnected: boolean;
  connectionStatus: WhatsAppSetupConnectionStatus;
  embeddedSignupAppId: string | null;
  embeddedSignupConfigId: string | null;
  graphApiVersion: string;
  displayPhoneNumber: string | null;
  verifiedName: string | null;
  businessAccountId: string | null;
  businessAccountName: string | null;
  businessAccountStatus: string | null;
  webhookSubscribed: boolean;
  connectedAt: string | null;
  lastVerifiedAt: string | null;
  capabilities: WhatsAppMessagingCapabilities;
}

export interface WhatsAppIntegration {
  status: WhatsAppIntegrationStatus;
  connected: boolean;
  businessAccountId: string | null;
  businessAccountName?: string | null;
  businessAccountStatus?: string | null;
  phoneNumberId: string | null;
  displayPhoneNumber: string | null;
  verifiedName: string | null;
  webhookSubscribed?: boolean;
  connectedAt: string | null;
  lastVerifiedAt?: string | null;
  updatedAt: string | null;
  disconnectedAt: string | null;
  lastError: string | null;
  serverConfigured: boolean;
  platformConfigured?: boolean;
  embeddedSignupEnabled?: boolean;
  embeddedSignupAppId: string | null;
  embeddedSignupConfigId: string | null;
  graphApiVersion: string;
}

export interface WhatsAppMedia {
  id: string;
  originalFilename: string;
  contentType: string;
  fileSize: number;
  providerMediaId: string | null;
  createdAt: string;
}

export interface WhatsAppMessageStatusEvent {
  id: string;
  status: WhatsAppMessageStatus;
  occurredAt: string;
  detail: string | null;
  createdAt: string;
}

export interface WhatsAppMessage {
  id: string;
  customerId: string;
  customerName: string | null;
  saleId: string | null;
  recipientPhone: string;
  messageType: WhatsAppMessageType;
  purpose: WhatsAppMessagePurpose;
  body: string | null;
  caption: string | null;
  templateName: string | null;
  templateLanguage: string | null;
  status: WhatsAppMessageStatus;
  providerMessageId: string | null;
  idempotencyKey: string;
  errorMessage: string | null;
  retryCount: number;
  nextAttemptAt: string | null;
  ambiguousOutcome: boolean;
  media: WhatsAppMedia | null;
  createdAt: string;
  sentAt: string | null;
  deliveredAt: string | null;
  readAt: string | null;
  failedAt: string | null;
}

export interface WhatsAppMessageStatusTimeline {
  messageId: string;
  status: WhatsAppMessageStatus;
  providerMessageId: string | null;
  errorMessage: string | null;
  retryCount: number;
  nextAttemptAt: string | null;
  ambiguousOutcome: boolean;
  sentAt: string | null;
  deliveredAt: string | null;
  readAt: string | null;
  failedAt: string | null;
  history: WhatsAppMessageStatusEvent[];
}

export interface WhatsAppTemplate {
  id: string;
  providerTemplateId: string | null;
  templateName: string;
  languageCode: string;
  status: WhatsAppTemplateStatus;
  category: string;
  bodyPreview: string | null;
  parameterCount: number;
  lastSyncedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface WhatsAppCustomerPolicy {
  customerId: string;
  customerName: string;
  customerPhone: string | null;
  normalizedPhone: string | null;
  whatsappEnabled: boolean;
  optedOut: boolean;
  whatsappConsentAt: string | null;
  whatsappOptOutAt: string | null;
  lastInboundWhatsappAt: string | null;
  withinCustomerServiceWindow: boolean;
  serviceWindowExpiresAt: string | null;
}

export interface EmbeddedSignupPayload {
  code: string;
  businessAccountId: string;
  phoneNumberId: string;
  displayPhoneNumber?: string | null;
  redirectUri?: string | null;
}

export interface SendWhatsAppTextPayload {
  customerId: string;
  saleId?: string | null;
  purpose?: WhatsAppMessagePurpose;
  text?: string | null;
  templateName?: string | null;
  templateLanguage?: string | null;
  templateParameters?: string[] | null;
  idempotencyKey: string;
}

export interface SendWhatsAppDocumentPayload {
  customerId: string;
  saleId?: string | null;
  purpose?: WhatsAppMessagePurpose;
  caption?: string | null;
  idempotencyKey: string;
  file?: File | null;
  useLatestSalePdf?: boolean;
}

export interface SendWhatsAppImagePayload {
  customerId: string;
  saleId?: string | null;
  purpose?: WhatsAppMessagePurpose;
  caption?: string | null;
  idempotencyKey: string;
  file: File;
}

export interface FetchWhatsAppMessagesParams {
  customerId?: string;
  saleId?: string;
  status?: WhatsAppMessageStatus;
  purpose?: WhatsAppMessagePurpose;
  page?: number;
  size?: number;
  sort?: string;
}

export const WHATSAPP_MAX_IMAGE_SIZE_BYTES = 5 * 1024 * 1024;
export const WHATSAPP_MAX_DOCUMENT_SIZE_BYTES = 16 * 1024 * 1024;

export const ALLOWED_WHATSAPP_DOCUMENT_TYPES = new Set(["application/pdf"]);
export const ALLOWED_WHATSAPP_IMAGE_TYPES = new Set(["image/jpeg", "image/jpg", "image/png"]);

export function validateWhatsAppAttachmentFile(
  file: Pick<File, "name" | "type" | "size">,
  kind: "DOCUMENT" | "IMAGE",
): string | null {
  if (!file.name || file.size <= 0) {
    return `O arquivo "${file.name || "sem nome"}" está vazio.`;
  }
  const lowerName = file.name.toLowerCase();
  const mime = (file.type || "").toLowerCase();

  if (kind === "DOCUMENT") {
    if (file.size > WHATSAPP_MAX_DOCUMENT_SIZE_BYTES) {
      return `O PDF "${file.name}" excede o limite de 16 MB.`;
    }
    const validExt = lowerName.endsWith(".pdf");
    const validMime = mime === "" || ALLOWED_WHATSAPP_DOCUMENT_TYPES.has(mime);
    if (!validExt || !validMime) {
      return `Formato inválido em "${file.name}". Selecione apenas arquivos PDF.`;
    }
    return null;
  }

  if (file.size > WHATSAPP_MAX_IMAGE_SIZE_BYTES) {
    return `A imagem "${file.name}" excede o limite de 5 MB.`;
  }
  const validExt =
    lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png");
  const validMime = mime === "" || ALLOWED_WHATSAPP_IMAGE_TYPES.has(mime);
  if (!validExt || !validMime) {
    return `Formato inválido em "${file.name}". Utilize apenas imagens JPG, JPEG ou PNG.`;
  }
  return null;
}

export function whatsappIntegrationStatusLabel(status: WhatsAppIntegrationStatus): string {
  switch (status) {
    case "CONNECTED":
      return "Conectado";
    case "DISCONNECTED":
      return "Desconectado";
    case "ERROR":
      return "Erro de conexão";
    default:
      return status;
  }
}

export function whatsappIntegrationStatusBadgeClass(status: WhatsAppIntegrationStatus): string {
  switch (status) {
    case "CONNECTED":
      return "bg-emerald-100 text-emerald-800";
    case "ERROR":
      return "bg-red-100 text-red-800";
    default:
      return "bg-zinc-100 text-zinc-700";
  }
}

export function whatsappMessageStatusLabel(status: WhatsAppMessageStatus): string {
  switch (status) {
    case "QUEUED":
      return "Na fila";
    case "RETRYING":
      return "Tentando reenvio";
    case "SENT":
      return "Enviado";
    case "DELIVERED":
      return "Entregue";
    case "READ":
      return "Lido";
    case "FAILED":
      return "Falhou";
    default:
      return status;
  }
}

export function whatsappMessageStatusBadgeClass(status: WhatsAppMessageStatus): string {
  switch (status) {
    case "QUEUED":
    case "RETRYING":
      return "bg-amber-50 text-amber-800 border border-amber-200";
    case "SENT":
      return "bg-blue-50 text-blue-700 border border-blue-200";
    case "DELIVERED":
      return "bg-emerald-50 text-emerald-700 border border-emerald-200";
    case "READ":
      return "bg-teal-50 text-teal-800 border border-teal-200";
    case "FAILED":
      return "bg-red-50 text-red-700 border border-red-200";
    default:
      return "bg-zinc-100 text-zinc-700 border border-zinc-200";
  }
}

export function whatsappPurposeLabel(purpose: WhatsAppMessagePurpose): string {
  switch (purpose) {
    case "SALES_STATEMENT":
      return "Comprovante de venda";
    case "PAYMENT_REMINDER":
      return "Lembrete de pagamento";
    case "PAYMENT_CONFIRMATION":
      return "Confirmação de pagamento";
    case "TEST":
      return "Teste";
    default:
      return "Geral";
  }
}

function moneyBr(raw: string | null | undefined): string {
  const num = Number(raw ?? 0);
  return (Number.isNaN(num) ? 0 : num).toLocaleString("pt-BR", {
    style: "currency",
    currency: "BRL",
  });
}

function dateBr(raw: string | null | undefined): string {
  if (!raw) return "—";
  const parts = raw.split("-");
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : raw;
}

export function buildSaleWhatsAppPreset(
  sale: Pick<
    Sale,
    | "id"
    | "customerName"
    | "saleDate"
    | "totalAmount"
    | "allocatedAmount"
    | "outstandingAmount"
    | "receivables"
  >,
  purpose: Extract<
    WhatsAppMessagePurpose,
    "SALES_STATEMENT" | "PAYMENT_REMINDER" | "PAYMENT_CONFIRMATION" | "GENERAL"
  >,
): string {
  const customer = sale.customerName || "Cliente";
  const shortId = sale.id.slice(0, 8).toUpperCase();
  if (purpose === "SALES_STATEMENT") {
    return [
      `Olá, ${customer}!`,
      "",
      `Segue o demonstrativo atualizado da sua venda #${shortId} (${dateBr(sale.saleDate)}).`,
      `Total: ${moneyBr(sale.totalAmount)}`,
      `Pago: ${moneyBr(sale.allocatedAmount)}`,
      `Saldo em aberto: ${moneyBr(sale.outstandingAmount)}`,
      "",
      "Qualquer dúvida estamos à disposição.",
    ].join("\n");
  }
  if (purpose === "PAYMENT_REMINDER") {
    const nextOpen = sale.receivables.find((r) => Number(r.outstandingAmount) > 0);
    return [
      `Olá, ${customer}!`,
      "",
      `Lembramos do pagamento pendente referente à venda #${shortId}.`,
      nextOpen
        ? `Parcela ${nextOpen.installmentNumber}/${nextOpen.installmentCount} · Vencimento: ${dateBr(nextOpen.dueDate)} · Valor em aberto: ${moneyBr(nextOpen.outstandingAmount)}`
        : `Saldo em aberto: ${moneyBr(sale.outstandingAmount)}`,
      "",
      "Caso já tenha efetuado o pagamento, por favor desconsidere esta mensagem.",
    ].join("\n");
  }
  if (purpose === "PAYMENT_CONFIRMATION") {
    return [
      `Olá, ${customer}!`,
      "",
      `Confirmamos o recebimento referente à venda #${shortId}.`,
      `Valor já pago: ${moneyBr(sale.allocatedAmount)}`,
      `Saldo restante: ${moneyBr(sale.outstandingAmount)}`,
      "",
      "Obrigado pela preferência!",
    ].join("\n");
  }
  return `Olá, ${customer}! Mensagem referente à venda #${shortId}.`;
}

export const WHATSAPP_UNAVAILABLE_MESSAGE =
  "Não foi possível iniciar a conexão com o WhatsApp. A integração está temporariamente indisponível. Entre em contato com o administrador da plataforma.";

export function sanitizeWhatsAppCompanyError(message: string | null | undefined): string {
  if (!message || !message.trim()) {
    return "Não foi possível concluir a operação no WhatsApp. Tente novamente.";
  }
  const normalized = message.trim();
  const upper = normalized.toUpperCase();
  if (
    upper.includes("APP_WHATSAPP_") ||
    upper.includes("META_APP_") ||
    upper.includes("TOKEN_ENCRYPTION_KEY") ||
    normalized.includes("Configuração Meta pendente") ||
    normalized.toLowerCase().includes("not configured on the server")
  ) {
    return WHATSAPP_UNAVAILABLE_MESSAGE;
  }
  return normalized;
}

async function handleResponse<T>(
  response: Response,
  fallbackMessage: string,
  sanitize = false,
): Promise<T> {
  if (!response.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await response.json()) as ApiErrorPayload;
    } catch {
      // ignore non-JSON
    }
    const rawMessage = payload?.message || `${fallbackMessage} (HTTP ${response.status})`;
    const finalMessage = sanitize ? sanitizeWhatsAppCompanyError(rawMessage) : rawMessage;
    throw new AuthError(finalMessage, response.status, payload);
  }
  return (await response.json()) as T;
}

function authHeaders(token: string, includeAccept = true): Record<string, string> {
  const headers: Record<string, string> = { Authorization: `Bearer ${token}` };
  if (includeAccept) {
    headers.Accept = "application/json";
  }
  return headers;
}

export async function fetchWhatsAppSetupStatus(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppSetupStatus> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/setup/status`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppSetupStatus>(
    response,
    "Falha ao consultar status de configuração do WhatsApp",
    true,
  );
}

export async function fetchWhatsAppIntegration(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppIntegration> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/integration`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppIntegration>(response, "Falha ao carregar integração WhatsApp", true);
}

export async function connectWhatsAppEmbeddedSignup(
  token: string,
  payload: EmbeddedSignupPayload,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppIntegration> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/integration/embedded-signup`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppIntegration>(
    response,
    "Falha ao conectar WhatsApp Business",
    true,
  );
}

export async function verifyWhatsAppConnection(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppIntegration> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/integration/verify`,
    { method: "POST", headers: authHeaders(token) },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppIntegration>(
    response,
    "Falha ao validar conexão com o WhatsApp",
    true,
  );
}

export async function disconnectWhatsAppIntegration(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<void> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/integration`,
    { method: "DELETE", headers: authHeaders(token) },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    await handleResponse<unknown>(response, "Falha ao desconectar WhatsApp Business");
  }
}

export async function sendWhatsAppTestMessage(
  token: string,
  payload: {
    customerId: string;
    text?: string;
    templateName?: string;
    templateLanguage?: string;
    templateParameters?: string[];
    idempotencyKey?: string;
  },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessage> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/integration/test`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessage>(response, "Falha ao enviar mensagem de teste");
}

export async function sendWhatsAppTextMessage(
  token: string,
  payload: SendWhatsAppTextPayload,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessage> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages/text`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessage>(response, "Falha ao enviar mensagem WhatsApp");
}

export async function sendWhatsAppDocumentMessage(
  token: string,
  payload: SendWhatsAppDocumentPayload,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessage> {
  const formData = new FormData();
  formData.append("customerId", payload.customerId);
  if (payload.saleId) formData.append("saleId", payload.saleId);
  if (payload.purpose) formData.append("purpose", payload.purpose);
  if (payload.caption) formData.append("caption", payload.caption);
  formData.append("idempotencyKey", payload.idempotencyKey);
  formData.append("useLatestSalePdf", String(Boolean(payload.useLatestSalePdf)));
  if (payload.file) {
    formData.append("file", payload.file);
  }

  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages/document`,
    {
      method: "POST",
      headers: authHeaders(token),
      body: formData,
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessage>(response, "Falha ao enviar documento PDF via WhatsApp");
}

export async function sendWhatsAppImageMessage(
  token: string,
  payload: SendWhatsAppImagePayload,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessage> {
  const formData = new FormData();
  formData.append("customerId", payload.customerId);
  if (payload.saleId) formData.append("saleId", payload.saleId);
  if (payload.purpose) formData.append("purpose", payload.purpose);
  if (payload.caption) formData.append("caption", payload.caption);
  formData.append("idempotencyKey", payload.idempotencyKey);
  formData.append("file", payload.file);

  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages/image`,
    {
      method: "POST",
      headers: authHeaders(token),
      body: formData,
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessage>(response, "Falha ao enviar imagem via WhatsApp");
}

export async function fetchWhatsAppMessages(
  token: string,
  params: FetchWhatsAppMessagesParams = {},
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<PageResponse<WhatsAppMessage>> {
  const query = new URLSearchParams();
  if (params.customerId) query.set("customerId", params.customerId);
  if (params.saleId) query.set("saleId", params.saleId);
  if (params.status) query.set("status", params.status);
  if (params.purpose) query.set("purpose", params.purpose);
  if (params.page !== undefined) query.set("page", String(params.page));
  if (params.size !== undefined) query.set("size", String(params.size));
  if (params.sort) query.set("sort", params.sort);

  const qs = query.toString();
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages${qs ? `?${qs}` : ""}`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<PageResponse<WhatsAppMessage>>(
    response,
    "Falha ao carregar histórico de mensagens WhatsApp",
  );
}

export async function fetchWhatsAppMessageById(
  token: string,
  messageId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessage> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages/${messageId}`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessage>(response, "Falha ao carregar mensagem WhatsApp");
}

export async function fetchWhatsAppMessageStatus(
  token: string,
  messageId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppMessageStatusTimeline> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/messages/${messageId}/status`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppMessageStatusTimeline>(
    response,
    "Falha ao carregar linha do tempo da mensagem",
  );
}

export async function downloadWhatsAppMedia(
  token: string,
  mediaId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<Blob> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/media/${mediaId}`,
    { headers: authHeaders(token, false), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    await handleResponse<unknown>(response, "Falha ao baixar anexo WhatsApp");
  }
  return await response.blob();
}

export async function fetchWhatsAppTemplates(
  token: string,
  status?: WhatsAppTemplateStatus,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppTemplate[]> {
  const qs = status ? `?status=${encodeURIComponent(status)}` : "";
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/templates${qs}`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppTemplate[]>(response, "Falha ao carregar templates WhatsApp");
}

export async function upsertWhatsAppTemplate(
  token: string,
  payload: {
    templateName: string;
    languageCode: string;
    category: string;
    status?: WhatsAppTemplateStatus;
    bodyPreview?: string | null;
    parameterCount?: number;
  },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppTemplate> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/templates`,
    {
      method: "POST",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppTemplate>(response, "Falha ao salvar template WhatsApp");
}

export async function syncWhatsAppTemplates(
  token: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppTemplate[]> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/templates/sync`,
    { method: "POST", headers: authHeaders(token) },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppTemplate[]>(
    response,
    "Falha ao sincronizar templates com a Meta",
  );
}

export async function deleteWhatsAppTemplate(
  token: string,
  templateId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<void> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/templates/${templateId}`,
    { method: "DELETE", headers: authHeaders(token) },
    fetchFn,
    baseUrl,
  );
  if (!response.ok) {
    await handleResponse<unknown>(response, "Falha ao excluir template WhatsApp");
  }
}

export async function fetchWhatsAppCustomerPolicy(
  token: string,
  customerId: string,
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppCustomerPolicy> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/customers/${customerId}/policy`,
    { headers: authHeaders(token), cache: "no-store" },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppCustomerPolicy>(
    response,
    "Falha ao consultar política de WhatsApp do cliente",
  );
}

export async function updateWhatsAppCustomerPolicy(
  token: string,
  customerId: string,
  payload: { whatsappEnabled: boolean; optedOut: boolean },
  fetchFn: typeof fetch = fetch,
  baseUrl: string = getApiBaseUrl(),
): Promise<WhatsAppCustomerPolicy> {
  const response = await authorizedFetch(
    `${baseUrl}/whatsapp/customers/${customerId}/policy`,
    {
      method: "PUT",
      headers: { ...authHeaders(token), "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    },
    fetchFn,
    baseUrl,
  );
  return handleResponse<WhatsAppCustomerPolicy>(
    response,
    "Falha ao atualizar consentimento de WhatsApp do cliente",
  );
}
