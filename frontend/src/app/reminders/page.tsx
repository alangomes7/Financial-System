"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { WhatsAppReminderModal } from "@/components/whatsapp-reminder-modal";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import {
  downloadReminderAttachment,
  fetchReminderById,
  fetchReminderConfig,
  fetchReminders,
  Reminder,
  ReminderAttachment,
  ReminderConfig,
  ReminderStatus,
  reminderStatusBadgeClass,
  reminderStatusLabel,
  sendExistingReminder,
} from "@/lib/reminders";
import { fetchSales, Sale } from "@/lib/sales";

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

function formatDateTime(isoStr: string | null | undefined): string {
  if (!isoStr) return "—";
  const dt = new Date(isoStr);
  if (Number.isNaN(dt.getTime())) return isoStr;
  return dt.toLocaleString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatDate(dateStr: string | null | undefined): string {
  if (!dateStr) return "—";
  const parts = dateStr.split("-");
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : dateStr;
}

function formatMoney(value: string | null | undefined): string {
  const num = Number(value ?? 0);
  if (Number.isNaN(num)) return "R$ 0,00";
  return num.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export default function RemindersPage() {
  const { token, account } = useAuth();
  const canManage = account?.accountType === "COMPANY";

  const [config, setConfig] = useState<ReminderConfig | null>(null);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | ReminderStatus>("ALL");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedReminder, setSelectedReminder] = useState<Reminder | null>(null);
  const [isSendingExisting, setIsSendingExisting] = useState(false);

  const [isSalePickerOpen, setIsSalePickerOpen] = useState(false);
  const [openSales, setOpenSales] = useState<Sale[]>([]);
  const [pickedSaleId, setPickedSaleId] = useState("");
  const [modalOpen, setModalOpen] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;
    fetchReminderConfig(token)
      .then((cfg) => {
        if (!cancelled) setConfig(cfg);
      })
      .catch(() => {
        // Non-blocking status pill
      });
    return () => {
      cancelled = true;
    };
  }, [token, canManage]);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchReminders(token, {
      search,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      page,
      size: 15,
      sort: "createdAt,desc",
    })
      .then((res) => {
        if (cancelled) return;
        setReminders(res.content);
        setTotalElements(res.totalElements);
        setTotalPages(res.totalPages);
        setLoadError(null);
        setIsLoading(false);
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        setLoadError(extractAuthErrorMessage(error));
        setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token, canManage, search, statusFilter, page, refreshTick]);

  const openNewReminderPicker = async () => {
    if (!token) return;
    setIsSalePickerOpen(true);
    try {
      const salesPage = await fetchSales(token, { size: 50, sort: "createdAt,desc" });
      const activeSales = salesPage.content.filter(
        (s) => s.status !== "CANCELLED" && s.status !== "REFUNDED",
      );
      setOpenSales(activeSales);
      setPickedSaleId(activeSales[0]?.id ?? "");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  const handleSendExisting = async (reminder: Reminder) => {
    if (!token) return;
    setIsSendingExisting(true);
    try {
      const updated = await sendExistingReminder(token, reminder.id);
      setSelectedReminder(updated);
      triggerReload();
      if (updated.status === "FAILED") {
        toast.error(updated.lastError || "Falha ao enviar lembrete pelo WhatsApp.");
      } else {
        toast.success("Lembrete enviado via WhatsApp com sucesso.");
      }
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsSendingExisting(false);
    }
  };

  const handleDownloadAttachment = async (
    reminderId: string,
    attachment: ReminderAttachment,
  ) => {
    if (!token) return;
    try {
      const blob = await downloadReminderAttachment(token, reminderId, attachment.id);
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = attachment.originalFilename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  if (!canManage) {
    return (
      <ProtectedRoute>
        <main id="main-content" className="mx-auto w-full max-w-6xl px-6 py-10">
          <p className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            Você não tem permissão para gerenciar lembretes.
          </p>
        </main>
      </ProtectedRoute>
    );
  }

  return (
    <ProtectedRoute>
      <main id="main-content" className="mx-auto w-full max-w-6xl flex-1 px-6 py-10">
        <header className="mb-8 flex flex-wrap items-center justify-between gap-4 border-b border-zinc-200 pb-6">
          <div>
            <Link href="/" className="text-sm text-zinc-500 hover:text-zinc-900">
              ← Painel
            </Link>
            <h1 className="mt-2 text-3xl font-semibold tracking-tight text-zinc-900">
              Lembretes de Pagamento
            </h1>
            <p className="mt-1 text-sm text-zinc-600">
              Histórico de notificações e cobranças enviadas aos clientes via WhatsApp.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            {config && (
              <span
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium ${
                  config.whatsappConfigured
                    ? "bg-emerald-50 text-emerald-800"
                    : "bg-amber-50 text-amber-900"
                }`}
              >
                <WhatsAppIcon className="h-3.5 w-3.5" />
                {config.whatsappConfigured
                  ? "WhatsApp Cloud API: Configurado"
                  : "WhatsApp Cloud API: Não configurado"}
              </span>
            )}
            <button
              type="button"
              onClick={() => void openNewReminderPicker()}
              className="inline-flex items-center gap-2 rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-800"
            >
              <WhatsAppIcon className="h-4 w-4" />
              Novo lembrete
            </button>
          </div>
        </header>

        <section className="rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
          <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
            <div>
              <h2 className="text-lg font-semibold text-zinc-900">Histórico de lembretes</h2>
              <p className="text-sm text-zinc-600">
                {totalElements}{" "}
                {totalElements === 1 ? "lembrete registrado" : "lembretes registrados"}
              </p>
            </div>
          </div>

          <div className="mb-4 grid gap-3 md:grid-cols-3">
            <label className="text-sm text-zinc-700 md:col-span-2">
              Buscar
              <input
                className={INPUT_CLASS}
                value={search}
                onChange={(event) => {
                  setPage(0);
                  setSearch(event.target.value);
                }}
                placeholder="Nome do cliente, telefone ou conteúdo da mensagem"
              />
            </label>
            <label className="text-sm text-zinc-700">
              Status
              <select
                className={INPUT_CLASS}
                value={statusFilter}
                onChange={(event) => {
                  setPage(0);
                  setStatusFilter(event.target.value as "ALL" | ReminderStatus);
                }}
              >
                <option value="ALL">Todos</option>
                <option value="DRAFT">Rascunho</option>
                <option value="PENDING">Pendente</option>
                <option value="SENT">Enviado</option>
                <option value="DELIVERED">Entregue</option>
                <option value="READ">Lido</option>
                <option value="FAILED">Falhou</option>
                <option value="CANCELLED">Cancelado</option>
              </select>
            </label>
          </div>

          {loadError && (
            <div className="mb-4 flex items-center justify-between rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
              <p>{loadError}</p>
              <button type="button" onClick={triggerReload} className="font-semibold underline">
                Tentar novamente
              </button>
            </div>
          )}

          {isLoading ? (
            <p className="py-10 text-center text-sm text-zinc-500">Carregando lembretes...</p>
          ) : !loadError && reminders.length === 0 ? (
            <div className="rounded-md border border-dashed border-zinc-300 px-4 py-10 text-center">
              <p className="font-medium text-zinc-800">Nenhum lembrete encontrado</p>
              <p className="mt-1 text-sm text-zinc-500">
                Envie um lembrete diretamente de uma venda ou clicando em &ldquo;Novo lembrete&rdquo;.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[780px] text-left text-sm">
                <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-3 py-3">Data / Hora</th>
                    <th className="px-3 py-3">Cliente / WhatsApp</th>
                    <th className="px-3 py-3">Venda / Parcela</th>
                    <th className="px-3 py-3">Anexos</th>
                    <th className="px-3 py-3">Status</th>
                    <th className="px-3 py-3">ID WhatsApp</th>
                    <th className="px-3 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {reminders.map((rem) => (
                    <tr key={rem.id} className="hover:bg-zinc-50">
                      <td className="px-3 py-3 text-xs text-zinc-700">
                        {formatDateTime(rem.sentAt ?? rem.createdAt)}
                      </td>
                      <td className="px-3 py-3">
                        <p className="font-medium text-zinc-900">{rem.customerName}</p>
                        <p className="text-xs text-zinc-500">
                          {rem.recipientPhone ? `+${rem.recipientPhone}` : rem.channel}
                        </p>
                      </td>
                      <td className="px-3 py-3 text-xs text-zinc-700">
                        <p>Venda #{rem.saleId.slice(0, 8)}</p>
                        {rem.installmentNumber != null && (
                          <p className="text-zinc-500">
                            Parcela {rem.installmentNumber}/{rem.installmentCount} · Venc.{" "}
                            {formatDate(rem.installmentDueDate)}
                          </p>
                        )}
                      </td>
                      <td className="px-3 py-3 text-xs text-zinc-700">
                        {rem.attachments.length === 0
                          ? "—"
                          : `${rem.attachments.length} arquivo(s)`}
                      </td>
                      <td className="px-3 py-3">
                        <span
                          className={`rounded-full px-2.5 py-1 text-xs font-medium ${reminderStatusBadgeClass(
                            rem.status,
                          )}`}
                        >
                          {reminderStatusLabel(rem.status)}
                        </span>
                      </td>
                      <td className="px-3 py-3 font-mono text-xs text-zinc-600">
                        {rem.providerMessageId || "—"}
                      </td>
                      <td className="px-3 py-3 text-right">
                        <button
                          type="button"
                          onClick={async () => {
                            if (!token) return;
                            try {
                              setSelectedReminder(await fetchReminderById(token, rem.id));
                            } catch (error: unknown) {
                              toast.error(extractAuthErrorMessage(error));
                            }
                          }}
                          className="font-medium text-zinc-700 underline"
                        >
                          Detalhes
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {!isLoading && !loadError && totalPages > 1 && (
            <div className="mt-4 flex items-center justify-between border-t border-zinc-200 pt-4 text-sm">
              <span className="text-zinc-600">
                Página {page + 1} de {totalPages}
              </span>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((c) => c - 1)}
                  className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                >
                  Anterior
                </button>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((c) => c + 1)}
                  className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                >
                  Próxima
                </button>
              </div>
            </div>
          )}
        </section>

        {selectedReminder && (
          <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
            <div className="mb-4 flex flex-wrap items-start justify-between gap-4 border-b border-zinc-100 pb-4">
              <div>
                <p className="text-xs font-medium uppercase text-zinc-500">
                  Lembrete #{selectedReminder.id.slice(0, 8)} · Venda #
                  {selectedReminder.saleId.slice(0, 8)}
                </p>
                <h2 className="mt-1 text-xl font-semibold text-zinc-900">
                  {selectedReminder.customerName}
                </h2>
                <p className="text-sm text-zinc-600">
                  WhatsApp:{" "}
                  {selectedReminder.recipientPhone
                    ? `+${selectedReminder.recipientPhone}`
                    : "Não informado"}{" "}
                  · Status:{" "}
                  <span
                    className={`rounded-full px-2 py-0.5 text-xs font-medium ${reminderStatusBadgeClass(
                      selectedReminder.status,
                    )}`}
                  >
                    {reminderStatusLabel(selectedReminder.status)}
                  </span>
                </p>
              </div>
              <div className="flex items-center gap-2">
                {selectedReminder.channel === "WHATSAPP" &&
                  (selectedReminder.status === "DRAFT" ||
                    selectedReminder.status === "FAILED") && (
                    <button
                      type="button"
                      disabled={isSendingExisting}
                      onClick={() => void handleSendExisting(selectedReminder)}
                      className="inline-flex items-center gap-1.5 rounded-md bg-emerald-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
                    >
                      <WhatsAppIcon className="h-4 w-4" />
                      {isSendingExisting
                        ? "Enviando..."
                        : selectedReminder.status === "DRAFT"
                          ? "Enviar lembrete"
                          : "Tentar novamente"}
                    </button>
                  )}
                <button
                  type="button"
                  onClick={() => setSelectedReminder(null)}
                  className="rounded border border-zinc-300 px-3 py-1.5 text-sm text-zinc-700"
                >
                  Fechar
                </button>
              </div>
            </div>

            <div className="grid gap-3 rounded-md bg-zinc-50 p-4 text-xs sm:grid-cols-3">
              <div>
                <p className="text-zinc-500">Data/hora do envio</p>
                <p className="font-semibold text-zinc-900">
                  {formatDateTime(selectedReminder.sentAt ?? selectedReminder.createdAt)}
                </p>
              </div>
              <div>
                <p className="text-zinc-500">ID da mensagem WhatsApp</p>
                <p className="font-mono font-semibold text-zinc-900">
                  {selectedReminder.providerMessageId || "—"}
                </p>
              </div>
              <div>
                <p className="text-zinc-500">Tentativas de envio</p>
                <p className="font-semibold text-zinc-900">{selectedReminder.attemptCount}</p>
              </div>
            </div>

            {selectedReminder.lastError && (
              <div className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-xs text-red-800">
                <p className="font-semibold">Erro registrado</p>
                <p className="mt-0.5">{selectedReminder.lastError}</p>
              </div>
            )}

            <div className="mt-4">
              <h3 className="mb-1.5 text-xs font-semibold uppercase tracking-wide text-zinc-500">
                Mensagem
              </h3>
              <pre className="whitespace-pre-wrap rounded-md border border-zinc-200 bg-zinc-50 p-3 font-sans text-sm text-zinc-800">
                {selectedReminder.messageContent || "—"}
              </pre>
            </div>

            <div className="mt-4">
              <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-zinc-500">
                Anexos ({selectedReminder.attachments.length})
              </h3>
              {selectedReminder.attachments.length === 0 ? (
                <p className="text-xs text-zinc-500">Nenhum anexo enviado neste lembrete.</p>
              ) : (
                <ul className="divide-y divide-zinc-200 rounded-md border border-zinc-200">
                  {selectedReminder.attachments.map((att) => (
                    <li
                      key={att.id}
                      className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 text-sm"
                    >
                      <div>
                        <p className="font-medium text-zinc-900">{att.originalFilename}</p>
                        <p className="text-xs text-zinc-500">
                          {att.contentType} · {formatBytes(att.fileSize)}
                          {att.whatsappMessageId ? ` · WA ID: ${att.whatsappMessageId}` : ""}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleDownloadAttachment(selectedReminder.id, att)}
                        className="rounded border border-zinc-300 px-3 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
                      >
                        Baixar / Visualizar
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {selectedReminder.deliveryAttempts.length > 0 && (
              <div className="mt-4">
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-zinc-500">
                  Histórico de tentativas e webhooks
                </h3>
                <ul className="divide-y divide-zinc-100 rounded-md border border-zinc-200 px-3 text-xs">
                  {selectedReminder.deliveryAttempts.map((att) => (
                    <li
                      key={att.id}
                      className="flex flex-wrap items-center justify-between gap-2 py-2"
                    >
                      <div>
                        <span className="font-semibold text-zinc-800">
                          Tentativa #{att.attemptNumber} · {reminderStatusLabel(att.status)}
                        </span>
                        <span className="ml-2 text-zinc-500">
                          {formatDateTime(att.attemptedAt)}
                        </span>
                        {att.failureReason && (
                          <p className="text-red-700">{att.failureReason}</p>
                        )}
                      </div>
                      <span className="font-mono text-zinc-500">
                        {att.providerMessageId || att.providerResponse || "—"}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </section>
        )}

        {isSalePickerOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
            <div className="w-full max-w-lg rounded-lg bg-white p-6 shadow-xl">
              <div className="mb-4 flex items-center justify-between border-b border-zinc-200 pb-3">
                <h2 className="text-lg font-semibold text-zinc-900">
                  Selecionar venda para enviar lembrete
                </h2>
                <button
                  type="button"
                  onClick={() => setIsSalePickerOpen(false)}
                  className="text-sm text-zinc-500 hover:text-zinc-900"
                >
                  Fechar
                </button>
              </div>
              {openSales.length === 0 ? (
                <p className="text-sm text-zinc-600">
                  Nenhuma venda elegível encontrada.{" "}
                  <Link href="/sales" className="font-medium underline">
                    Ir para vendas
                  </Link>
                </p>
              ) : (
                <div className="space-y-4">
                  <label className="block text-sm text-zinc-700">
                    Venda *
                    <select
                      className={INPUT_CLASS}
                      value={pickedSaleId}
                      onChange={(event) => setPickedSaleId(event.target.value)}
                    >
                      {openSales.map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.customerName} · {formatDate(s.saleDate)} · Aberto:{" "}
                          {formatMoney(s.outstandingAmount)}
                        </option>
                      ))}
                    </select>
                  </label>
                  <div className="flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setIsSalePickerOpen(false)}
                      className="rounded-md border border-zinc-300 px-4 py-2 text-sm text-zinc-700"
                    >
                      Cancelar
                    </button>
                    <button
                      type="button"
                      disabled={!pickedSaleId}
                      onClick={() => {
                        setIsSalePickerOpen(false);
                        setModalOpen(true);
                      }}
                      className="rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
                    >
                      Continuar
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        <WhatsAppReminderModal
          open={modalOpen}
          token={token}
          saleId={pickedSaleId || null}
          onClose={() => setModalOpen(false)}
          onReminderCreated={() => triggerReload()}
        />
      </main>
    </ProtectedRoute>
  );
}
