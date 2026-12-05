"use client";

import React, { useEffect, useState } from "react";
import { toast } from "react-toastify";
import { extractAuthErrorMessage } from "@/lib/auth";
import {
  downloadWhatsAppMedia,
  fetchWhatsAppMessages,
  fetchWhatsAppMessageStatus,
  WhatsAppMessage,
  WhatsAppMessageStatus,
  WhatsAppMessageStatusTimeline,
  whatsappPurposeLabel,
} from "@/lib/whatsapp";
import { WhatsAppStatusBadge } from "./WhatsAppStatusBadge";

interface WhatsAppMessageHistoryProps {
  token: string | null;
  saleId?: string | null;
  customerId?: string | null;
  refreshKey?: number;
  pageSize?: number;
}

function formatDateTime(iso: string | null): string {
  if (!iso) return "—";
  const dt = new Date(iso);
  return Number.isNaN(dt.getTime())
    ? iso
    : dt.toLocaleString("pt-BR", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
}

export function WhatsAppMessageHistory({
  token,
  saleId,
  customerId,
  refreshKey = 0,
  pageSize = 10,
}: WhatsAppMessageHistoryProps) {
  const [messages, setMessages] = useState<WhatsAppMessage[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState<"ALL" | WhatsAppMessageStatus>("ALL");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [manualReloadTick, setManualReloadTick] = useState(0);

  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [timelines, setTimelines] = useState<Record<string, WhatsAppMessageStatusTimeline>>({});

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    fetchWhatsAppMessages(token, {
      saleId: saleId || undefined,
      customerId: customerId || undefined,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      page,
      size: pageSize,
      sort: "createdAt,desc",
    })
      .then((res) => {
        if (cancelled) return;
        setMessages(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
        setError(null);
        setLoading(false);
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(extractAuthErrorMessage(cause));
        setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, saleId, customerId, statusFilter, page, pageSize, refreshKey, manualReloadTick]);

  const triggerReload = () => {
    setLoading(true);
    setManualReloadTick((t) => t + 1);
  };

  const toggleTimeline = async (messageId: string) => {
    if (expandedId === messageId) {
      setExpandedId(null);
      return;
    }
    setExpandedId(messageId);
    if (!token || timelines[messageId]) {
      return;
    }
    try {
      const timeline = await fetchWhatsAppMessageStatus(token, messageId);
      setTimelines((curr) => ({ ...curr, [messageId]: timeline }));
    } catch (cause: unknown) {
      toast.error(extractAuthErrorMessage(cause));
    }
  };

  const handleDownloadMedia = async (mediaId: string, filename: string) => {
    if (!token) return;
    try {
      const blob = await downloadWhatsAppMedia(token, mediaId);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = filename;
      anchor.click();
      URL.revokeObjectURL(url);
    } catch (cause: unknown) {
      toast.error(extractAuthErrorMessage(cause));
    }
  };

  return (
    <section className="rounded-xl border border-zinc-200 bg-white p-5 shadow-xs">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-zinc-900">
            Histórico de mensagens WhatsApp
          </h3>
          <p className="text-xs text-zinc-500">
            {totalElements} {totalElements === 1 ? "registro" : "registros"}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <select
            aria-label="Filtrar por status"
            value={statusFilter}
            onChange={(e) => {
              setPage(0);
              setLoading(true);
              setStatusFilter(e.target.value as "ALL" | WhatsAppMessageStatus);
            }}
            className="rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-xs text-zinc-800"
          >
            <option value="ALL">Todos os status</option>
            <option value="QUEUED">Na fila</option>
            <option value="RETRYING">Tentando reenvio</option>
            <option value="SENT">Enviado</option>
            <option value="DELIVERED">Entregue</option>
            <option value="READ">Lido</option>
            <option value="FAILED">Falhou</option>
          </select>
          <button
            type="button"
            onClick={triggerReload}
            className="rounded-md border border-zinc-300 px-2.5 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
          >
            Atualizar
          </button>
        </div>
      </div>

      {error && (
        <p role="alert" className="mb-3 rounded border border-red-200 bg-red-50 p-3 text-xs text-red-800">
          {error}
        </p>
      )}

      {loading ? (
        <p className="py-6 text-center text-xs text-zinc-500">Carregando histórico...</p>
      ) : messages.length === 0 ? (
        <p className="py-6 text-center text-xs text-zinc-500">
          Nenhuma mensagem WhatsApp registrada para este filtro.
        </p>
      ) : (
        <ul className="divide-y divide-zinc-200 rounded-lg border border-zinc-200">
          {messages.map((msg) => {
            const timeline = timelines[msg.id];
            const isExpanded = expandedId === msg.id;
            return (
              <li key={msg.id} className="p-3 text-xs">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <WhatsAppStatusBadge status={msg.status} />
                      <span className="font-semibold text-zinc-900">
                        {msg.customerName || "Cliente"} (+{msg.recipientPhone})
                      </span>
                      <span className="rounded bg-zinc-100 px-1.5 py-0.5 text-[11px] text-zinc-700">
                        {msg.messageType} · {whatsappPurposeLabel(msg.purpose)}
                      </span>
                      <span className="text-zinc-500">
                        {formatDateTime(msg.sentAt ?? msg.createdAt)}
                      </span>
                    </div>

                    {msg.body && (
                      <p className="whitespace-pre-line text-zinc-700">{msg.body}</p>
                    )}

                    {msg.media && (
                      <div className="flex items-center gap-2 text-zinc-600">
                        <span>Anexo: {msg.media.originalFilename}</span>
                        <button
                          type="button"
                          onClick={() =>
                            void handleDownloadMedia(
                              msg.media!.id,
                              msg.media!.originalFilename,
                            )
                          }
                          className="font-medium text-emerald-700 underline hover:text-emerald-800"
                        >
                          Baixar
                        </button>
                      </div>
                    )}

                    {msg.errorMessage && (
                      <p className="rounded border border-red-200 bg-red-50 px-2 py-1 text-red-800">
                        Erro: {msg.errorMessage}
                        {msg.ambiguousOutcome
                          ? " (timeout ambíguo — reenvio automático bloqueado para evitar duplicidade)"
                          : ""}
                      </p>
                    )}
                  </div>

                  <div className="flex shrink-0 flex-col items-end gap-1">
                    {msg.providerMessageId && (
                      <span className="font-mono text-[11px] text-zinc-500">
                        {msg.providerMessageId}
                      </span>
                    )}
                    <button
                      type="button"
                      onClick={() => void toggleTimeline(msg.id)}
                      className="text-xs font-medium text-zinc-700 underline hover:text-zinc-900"
                    >
                      {isExpanded ? "Ocultar detalhes" : "Ver status de entrega"}
                    </button>
                  </div>
                </div>

                {isExpanded && (
                  <div className="mt-3 rounded-md border border-zinc-200 bg-zinc-50 p-3">
                    {!timeline ? (
                      <p className="text-zinc-500">Carregando eventos de entrega...</p>
                    ) : timeline.history.length === 0 ? (
                      <p className="text-zinc-500">Nenhum evento detalhado registrado.</p>
                    ) : (
                      <ul className="space-y-1.5">
                        {timeline.history.map((ev) => (
                          <li key={ev.id} className="flex flex-wrap items-center gap-2">
                            <WhatsAppStatusBadge status={ev.status} />
                            <span className="text-zinc-600">
                              {formatDateTime(ev.occurredAt)}
                            </span>
                            {ev.detail && <span className="text-zinc-700">— {ev.detail}</span>}
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}

      {totalPages > 1 && (
        <div className="mt-3 flex items-center justify-between text-xs text-zinc-600">
          <span>
            Página {page + 1} de {totalPages}
          </span>
          <div className="flex gap-2">
            <button
              type="button"
              disabled={page === 0}
              onClick={() => setPage((p) => p - 1)}
              className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
            >
              Anterior
            </button>
            <button
              type="button"
              disabled={page + 1 >= totalPages}
              onClick={() => setPage((p) => p + 1)}
              className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
            >
              Próxima
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
