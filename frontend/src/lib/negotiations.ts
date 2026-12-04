import { authorizedFetch, getApiBaseUrl } from "./api";
import { ApiErrorPayload, AuthError } from "./auth";
import { PageResponse } from "./customers";

export type NegotiationStatus = "OPEN" | "AGREED" | "PROMISE_BROKEN" | "CLOSED" | "CANCELLED";

export interface NegotiationInteraction {
  id: string;
  occurredAt: string;
  note: string;
  outcome: string | null;
  responsibleName: string;
}

export interface NegotiationAttachment {
  id: string;
  fileName: string;
  contentType: string;
  fileSize: number;
  storageKey: string;
  createdAt: string;
}

export interface Negotiation {
  id: string;
  customerId: string;
  customerName: string;
  receivableId: string | null;
  responsibleName: string;
  status: NegotiationStatus;
  outcome: string | null;
  nextFollowUpDate: string | null;
  pendingFollowUp: boolean;
  overdue: boolean;
  interactions: NegotiationInteraction[];
  attachments: NegotiationAttachment[];
  createdAt: string;
  updatedAt: string;
}

export interface NegotiationFilters {
  customerId?: string;
  receivableId?: string;
  status?: NegotiationStatus;
  pendingFollowUp?: boolean;
  overdue?: boolean;
  page?: number;
  size?: number;
}

function headers(token: string) {
  return { Authorization: `Bearer ${token}`, Accept: "application/json" };
}

async function response<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let payload: ApiErrorPayload | undefined;
    try {
      payload = (await res.json()) as ApiErrorPayload;
    } catch {
      // ignore
    }
    throw new AuthError(
      payload?.message || `Falha na operação de negociações (HTTP ${res.status})`,
      res.status,
      payload,
    );
  }
  return (await res.json()) as T;
}

export async function fetchNegotiations(
  token: string,
  f: NegotiationFilters = {},
  fetchFn: typeof fetch = fetch,
  baseUrl = getApiBaseUrl(),
): Promise<PageResponse<Negotiation>> {
  const q = new URLSearchParams();
  if (f.customerId) q.set("customerId", f.customerId);
  if (f.receivableId) q.set("receivableId", f.receivableId);
  if (f.status) q.set("status", f.status);
  if (f.pendingFollowUp !== undefined) q.set("pendingFollowUp", String(f.pendingFollowUp));
  if (f.overdue !== undefined) q.set("overdue", String(f.overdue));
  if (f.page !== undefined) q.set("page", String(f.page));
  if (f.size !== undefined) q.set("size", String(f.size));
  return response<PageResponse<Negotiation>>(
    await authorizedFetch(
      `${baseUrl}/finance/negotiations${q.toString() ? `?${q}` : ""}`,
      { headers: headers(token), cache: "no-store" },
      fetchFn,
      baseUrl,
    ),
  );
}

export async function createNegotiation(
  token: string,
  data: {
    customerId: string;
    receivableId?: string;
    responsibleName: string;
    status?: NegotiationStatus;
    outcome?: string;
    nextFollowUpDate?: string;
  },
  fetchFn: typeof fetch = fetch,
  baseUrl = getApiBaseUrl(),
): Promise<Negotiation> {
  return response<Negotiation>(
    await authorizedFetch(
      `${baseUrl}/finance/negotiations`,
      {
        method: "POST",
        headers: { ...headers(token), "Content-Type": "application/json" },
        body: JSON.stringify(data),
      },
      fetchFn,
      baseUrl,
    ),
  );
}

export async function addNegotiationInteraction(
  token: string,
  id: string,
  data: { occurredAt?: string; note: string; outcome?: string; responsibleName?: string },
  fetchFn: typeof fetch = fetch,
  baseUrl = getApiBaseUrl(),
): Promise<Negotiation> {
  return response<Negotiation>(
    await authorizedFetch(
      `${baseUrl}/finance/negotiations/${id}/interactions`,
      {
        method: "POST",
        headers: { ...headers(token), "Content-Type": "application/json" },
        body: JSON.stringify(data),
      },
      fetchFn,
      baseUrl,
    ),
  );
}
