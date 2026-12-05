"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { WhatsAppReminderModal } from "@/components/whatsapp-reminder-modal";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { getBusinessToday } from "@/lib/dashboard";
import {
  AccountReceivable,
  cancelReceivable,
  fetchReceivableById,
  fetchReceivables,
  PaymentMethod,
  ReceivableStatus,
  recordReceivablePayment,
  writeOffReceivable,
} from "@/lib/sales";

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

function formatMoney(value: string | null | undefined): string {
  if (!value) return "R$ 0,00";
  const num = Number(value);
  if (Number.isNaN(num)) return `R$ ${value}`;
  return num.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

function formatDate(dateStr: string | null | undefined): string {
  if (!dateStr) return "—";
  const parts = dateStr.split("-");
  if (parts.length === 3) {
    return `${parts[2]}/${parts[1]}/${parts[0]}`;
  }
  return dateStr;
}

function receivableStatusLabel(status: ReceivableStatus): string {
  switch (status) {
    case "OPEN":
      return "Em aberto";
    case "PARTIALLY_PAID":
      return "Parcialmente pago";
    case "PAID":
      return "Pago";
    case "OVERDUE":
      return "Vencido";
    case "CANCELLED":
      return "Cancelado";
    case "WRITTEN_OFF":
      return "Baixado (incobrável)";
    default:
      return status;
  }
}

function receivableStatusBadgeClass(status: ReceivableStatus): string {
  switch (status) {
    case "PAID":
      return "bg-emerald-50 text-emerald-700";
    case "PARTIALLY_PAID":
      return "bg-blue-50 text-blue-700";
    case "OVERDUE":
      return "bg-red-50 text-red-700";
    case "CANCELLED":
    case "WRITTEN_OFF":
      return "bg-zinc-100 text-zinc-600";
    default:
      return "bg-amber-50 text-amber-800";
  }
}

export default function ReceivablesPage() {
  const { token, account } = useAuth();
  const canManage = account?.accountType === "COMPANY";

  const [receivables, setReceivables] = useState<AccountReceivable[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | ReceivableStatus>("ALL");
  const [dueFrom, setDueFrom] = useState("");
  const [dueTo, setDueTo] = useState("");
  const [sort, setSort] = useState("dueDate,asc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedReceivable, setSelectedReceivable] = useState<AccountReceivable | null>(null);
  const [paymentAmount, setPaymentAmount] = useState("");
  const [paymentDate, setPaymentDate] = useState("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentReference, setPaymentReference] = useState("");
  const [isPaying, setIsPaying] = useState(false);

  const [actionReason, setActionReason] = useState("");
  const [isActionLoading, setIsActionLoading] = useState(false);
  const [pendingAction, setPendingAction] = useState<"WRITE_OFF" | "CANCEL" | null>(null);
  const [reminderModalOpen, setReminderModalOpen] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchReceivables(token, {
      search,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      dueFrom: dueFrom || undefined,
      dueTo: dueTo || undefined,
      page,
      size: 10,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setReceivables(result.content);
        setTotalElements(result.totalElements);
        setTotalPages(result.totalPages);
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
  }, [token, canManage, search, statusFilter, dueFrom, dueTo, page, sort, refreshTick]);

  const handleRecordPayment = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedReceivable) return;
    if (!paymentAmount.trim()) {
      toast.error("Informe o valor do recebimento.");
      return;
    }

    setIsPaying(true);
    try {
      const updated = await recordReceivablePayment(token, selectedReceivable.id, {
        amount: paymentAmount.trim(),
        paymentDate: paymentDate || null,
        method: paymentMethod,
        reference: paymentReference.trim() || null,
      });
      setSelectedReceivable(updated);
      setPaymentAmount("");
      setPaymentReference("");
      triggerReload();
      toast.success("Recebimento registrado com sucesso.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsPaying(false);
    }
  };

  const handleRequestAction = (action: "WRITE_OFF" | "CANCEL") => {
    if (!token || !selectedReceivable) return;
    if (!actionReason.trim()) {
      toast.error("Informe o motivo para baixa ou cancelamento.");
      return;
    }
    setPendingAction(action);
  };

  const handleConfirmAction = async () => {
    if (!token || !selectedReceivable || !pendingAction || !actionReason.trim()) return;
    setIsActionLoading(true);
    try {
      const updated =
        pendingAction === "WRITE_OFF"
          ? await writeOffReceivable(token, selectedReceivable.id, actionReason.trim())
          : await cancelReceivable(token, selectedReceivable.id, actionReason.trim());
      setSelectedReceivable(updated);
      setActionReason("");
      setPendingAction(null);
      triggerReload();
      toast.success(
        pendingAction === "WRITE_OFF"
          ? "Título baixado como incobrável."
          : "Título cancelado.",
      );
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsActionLoading(false);
    }
  };

  if (!canManage) {
    return (
      <ProtectedRoute>
        <main id="main-content" className="mx-auto w-full max-w-6xl px-6 py-10">
          <p className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            Você não tem permissão para gerenciar contas a receber.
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
              Contas a Receber
            </h1>
          </div>
          <div className="flex items-center gap-3">
            <Link
              href="/sales"
              className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
            >
              Ir para vendas
            </Link>
          </div>
        </header>

        <section className="rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-lg font-semibold text-zinc-900">Títulos e parcelas</h2>
              <p className="text-sm text-zinc-600">
                {totalElements} {totalElements === 1 ? "título encontrado" : "títulos encontrados"}
              </p>
            </div>
          </div>

          <div className="mb-4 grid gap-3 md:grid-cols-5">
            <label className="text-sm text-zinc-700">
              Buscar cliente
              <input
                className={INPUT_CLASS}
                value={search}
                onChange={(event) => {
                  setPage(0);
                  setSearch(event.target.value);
                }}
                placeholder="Nome ou CPF"
              />
            </label>
            <label className="text-sm text-zinc-700">
              Situação
              <select
                className={INPUT_CLASS}
                value={statusFilter}
                onChange={(event) => {
                  setPage(0);
                  setStatusFilter(event.target.value as "ALL" | ReceivableStatus);
                }}
              >
                <option value="ALL">Todas</option>
                <option value="OPEN">Em aberto</option>
                <option value="PARTIALLY_PAID">Parcialmente pago</option>
                <option value="OVERDUE">Vencidos</option>
                <option value="PAID">Pagos</option>
                <option value="CANCELLED">Cancelados</option>
                <option value="WRITTEN_OFF">Baixados (incobráveis)</option>
              </select>
            </label>
            <label className="text-sm text-zinc-700">
              Vencimento de
              <input
                type="date"
                className={INPUT_CLASS}
                value={dueFrom}
                onChange={(event) => {
                  setPage(0);
                  setDueFrom(event.target.value);
                }}
              />
            </label>
            <label className="text-sm text-zinc-700">
              Vencimento até
              <input
                type="date"
                className={INPUT_CLASS}
                value={dueTo}
                onChange={(event) => {
                  setPage(0);
                  setDueTo(event.target.value);
                }}
              />
            </label>
            <label className="text-sm text-zinc-700">
              Ordenar por
              <select
                className={INPUT_CLASS}
                value={sort}
                onChange={(event) => {
                  setPage(0);
                  setSort(event.target.value);
                }}
              >
                <option value="dueDate,asc">Vencimento (próximos)</option>
                <option value="dueDate,desc">Vencimento (distantes)</option>
                <option value="outstandingAmount,desc">Maior saldo aberto</option>
                <option value="originalAmount,desc">Maior valor original</option>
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
            <p className="py-10 text-center text-sm text-zinc-500">
              Carregando contas a receber...
            </p>
          ) : !loadError && receivables.length === 0 ? (
            <div className="rounded-md border border-dashed border-zinc-300 px-4 py-10 text-center">
              <p className="font-medium text-zinc-800">Nenhum título encontrado</p>
              <p className="mt-1 text-sm text-zinc-500">
                Ajuste os filtros ou confirme uma venda para gerar títulos a receber.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[780px] text-left text-sm">
                <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-3 py-3">Cliente</th>
                    <th className="px-3 py-3">Parcela</th>
                    <th className="px-3 py-3">Vencimento</th>
                    <th className="px-3 py-3">Valor original</th>
                    <th className="px-3 py-3">Recebido</th>
                    <th className="px-3 py-3">Saldo em aberto</th>
                    <th className="px-3 py-3">Status</th>
                    <th className="px-3 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {receivables.map((rec) => (
                    <tr key={rec.id} className="hover:bg-zinc-50">
                      <td className="px-3 py-3">
                        <button
                          type="button"
                          onClick={async () => {
                            if (!token) return;
                            try {
                              const fresh = await fetchReceivableById(token, rec.id);
                              setSelectedReceivable(fresh);
                              setPaymentDate(getBusinessToday());
                              setPaymentAmount(
                                Number(fresh.outstandingAmount) > 0
                                  ? fresh.outstandingAmount
                                  : "",
                              );
                            } catch (err) {
                              toast.error(extractAuthErrorMessage(err));
                            }
                          }}
                          className="text-left font-medium text-zinc-900 hover:underline"
                        >
                          {rec.customerName}
                        </button>
                        <p className="mt-0.5 text-xs text-zinc-500">CPF: {rec.customerCpf}</p>
                      </td>
                      <td className="px-3 py-3">
                        {rec.installmentNumber}/{rec.installmentCount}
                      </td>
                      <td className="px-3 py-3 font-medium">
                        {formatDate(rec.dueDate)}
                      </td>
                      <td className="px-3 py-3">{formatMoney(rec.originalAmount)}</td>
                      <td className="px-3 py-3 text-emerald-700">
                        {formatMoney(rec.allocatedAmount)}
                      </td>
                      <td className="px-3 py-3 font-semibold text-zinc-900">
                        {formatMoney(rec.outstandingAmount)}
                      </td>
                      <td className="px-3 py-3">
                        <span
                          className={`rounded-full px-2.5 py-1 text-xs font-medium ${receivableStatusBadgeClass(
                            rec.status,
                          )}`}
                        >
                          {receivableStatusLabel(rec.status)}
                        </span>
                      </td>
                      <td className="px-3 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedReceivable(rec);
                            setPaymentDate(getBusinessToday());
                            setPaymentAmount(
                              Number(rec.outstandingAmount) > 0
                                ? rec.outstandingAmount
                                : "",
                            );
                          }}
                          className="font-medium text-zinc-700 underline"
                        >
                          Gerenciar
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
                  onClick={() => setPage((current) => current - 1)}
                  className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                >
                  Anterior
                </button>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((current) => current + 1)}
                  className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                >
                  Próxima
                </button>
              </div>
            </div>
          )}
        </section>

        {selectedReceivable && (
          <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
            <div className="mb-4 flex flex-wrap items-start justify-between gap-4 border-b border-zinc-100 pb-4">
              <div>
                <p className="text-xs font-medium uppercase text-zinc-500">
                  Título #{selectedReceivable.id.slice(0, 8)} · Parcela{" "}
                  {selectedReceivable.installmentNumber}/{selectedReceivable.installmentCount}
                </p>
                <h2 className="mt-1 text-xl font-semibold text-zinc-900">
                  {selectedReceivable.customerName} (CPF {selectedReceivable.customerCpf})
                </h2>
                <p className="text-sm text-zinc-600">
                  Vencimento: {formatDate(selectedReceivable.dueDate)} · Status:{" "}
                  <span className="font-semibold">
                    {receivableStatusLabel(selectedReceivable.status)}
                  </span>
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedReceivable(null)}
                className="rounded border border-zinc-300 px-3 py-1.5 text-sm text-zinc-700"
              >
                Fechar
              </button>
            </div>

            <div className="grid gap-3 rounded-md bg-zinc-50 p-4 text-sm sm:grid-cols-3">
              <div>
                <p className="text-xs text-zinc-500">Valor original da parcela</p>
                <p className="text-base font-semibold text-zinc-900">
                  {formatMoney(selectedReceivable.originalAmount)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Total já recebido</p>
                <p className="text-base font-semibold text-emerald-700">
                  {formatMoney(selectedReceivable.allocatedAmount)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Saldo pendente</p>
                <p className="text-base font-semibold text-zinc-900">
                  {formatMoney(selectedReceivable.outstandingAmount)}
                </p>
              </div>
            </div>

            <div className="mt-5">
              <h3 className="mb-2 text-sm font-semibold uppercase tracking-wide text-zinc-500">
                Histórico de pagamentos alocados
              </h3>
              {selectedReceivable.paymentHistory.length === 0 ? (
                <p className="text-sm text-zinc-500">
                  Nenhum pagamento registrado para este título até o momento.
                </p>
              ) : (
                <ul className="divide-y divide-zinc-100 rounded-md border border-zinc-200 px-3">
                  {selectedReceivable.paymentHistory.map((alloc) => (
                    <li
                      key={alloc.id}
                      className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-sm"
                    >
                      <div>
                        <span className="font-medium text-zinc-900">
                          {alloc.method} em {formatDate(alloc.paymentDate)}
                        </span>
                        {alloc.reference && (
                          <span className="ml-2 text-xs text-zinc-500">
                            Ref.: {alloc.reference}
                          </span>
                        )}
                      </div>
                      <span className="font-semibold text-emerald-700">
                        + {formatMoney(alloc.amount)}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {selectedReceivable.writeOff && (
              <div className="mt-4 rounded-md border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                <p className="font-semibold">
                  Baixa por incobrabilidade ({formatMoney(selectedReceivable.writeOff.amount)})
                </p>
                <p className="text-xs">
                  Data: {formatDate(selectedReceivable.writeOff.writtenOffAt)} · Motivo:{" "}
                  {selectedReceivable.writeOff.reason}
                </p>
              </div>
            )}

            {selectedReceivable.cancellationReason && (
              <div className="mt-4 rounded-md border border-zinc-200 bg-zinc-50 p-3 text-sm text-zinc-700">
                <p className="font-semibold">Título cancelado</p>
                <p className="text-xs">Motivo: {selectedReceivable.cancellationReason}</p>
              </div>
            )}

            {(selectedReceivable.persistedStatus === "OPEN" ||
              selectedReceivable.persistedStatus === "PARTIALLY_PAID") &&
              Number(selectedReceivable.outstandingAmount) > 0 && (
                <>
                  <div className="mt-6 border-t border-zinc-200 pt-5">
                    <h3 className="mb-3 font-semibold text-zinc-900">
                      Registrar recebimento (total ou parcial)
                    </h3>
                    <form
                      onSubmit={handleRecordPayment}
                      className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5"
                    >
                      <label className="text-sm text-zinc-700">
                        Valor recebido (R$) *
                        <input
                          className={INPUT_CLASS}
                          type="text"
                          inputMode="decimal"
                          value={paymentAmount}
                          onChange={(event) => setPaymentAmount(event.target.value)}
                          placeholder="Ex.: 150.00"
                          required
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Data do recebimento *
                        <input
                          type="date"
                          className={INPUT_CLASS}
                          value={paymentDate}
                          onChange={(event) => setPaymentDate(event.target.value)}
                          required
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Forma de pagamento *
                        <select
                          className={INPUT_CLASS}
                          value={paymentMethod}
                          onChange={(event) =>
                            setPaymentMethod(event.target.value as PaymentMethod)
                          }
                        >
                          <option value="PIX">PIX</option>
                          <option value="BANK_TRANSFER">Transferência</option>
                          <option value="BOLETO">Boleto</option>
                          <option value="CREDIT_CARD">Cartão de crédito</option>
                          <option value="DEBIT_CARD">Cartão de débito</option>
                          <option value="CASH">Dinheiro</option>
                          <option value="OTHER">Outro</option>
                        </select>
                      </label>
                      <label className="text-sm text-zinc-700">
                        Referência / comprovante
                        <input
                          className={INPUT_CLASS}
                          value={paymentReference}
                          onChange={(event) => setPaymentReference(event.target.value)}
                          placeholder="NSU / ID transação"
                        />
                      </label>
                      <div className="flex flex-wrap items-end gap-2 sm:col-span-2 lg:col-span-5">
                        <button
                          type="submit"
                          disabled={isPaying}
                          className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                        >
                          {isPaying ? "Salvando..." : "Confirmar recebimento"}
                        </button>
                        <button
                          type="button"
                          onClick={() => setReminderModalOpen(true)}
                          className="inline-flex items-center gap-2 rounded-md border border-emerald-600 bg-emerald-50 px-4 py-2 text-sm font-medium text-emerald-800 hover:bg-emerald-100"
                        >
                          <WhatsAppIcon className="h-4 w-4 text-emerald-700" />
                          Enviar lembrete
                        </button>
                      </div>
                    </form>
                  </div>

                  <div className="mt-6 border-t border-zinc-200 pt-5">
                    <h3 className="mb-2 font-semibold text-zinc-900">
                      Baixa por incobrabilidade (Write-off) ou Cancelamento
                    </h3>
                    <div className="flex flex-wrap items-end gap-3">
                      <label className="flex-1 text-sm text-zinc-700">
                        Motivo (obrigatório para auditoria)
                        <input
                          className={INPUT_CLASS}
                          value={actionReason}
                          onChange={(event) => setActionReason(event.target.value)}
                          placeholder="Descreva o motivo da baixa ou cancelamento"
                        />
                      </label>
                      <button
                        type="button"
                        disabled={isActionLoading}
                        onClick={() => handleRequestAction("WRITE_OFF")}
                        className="rounded-md border border-amber-300 bg-amber-50 px-4 py-2 text-sm font-medium text-amber-900 hover:bg-amber-100 disabled:opacity-50"
                      >
                        Baixar saldo (Write-off)
                      </button>
                      {Number(selectedReceivable.allocatedAmount) === 0 && (
                        <button
                          type="button"
                          disabled={isActionLoading}
                          onClick={() => handleRequestAction("CANCEL")}
                          className="rounded-md border border-red-300 bg-red-50 px-4 py-2 text-sm font-medium text-red-800 hover:bg-red-100 disabled:opacity-50"
                        >
                          Cancelar título
                        </button>
                      )}
                    </div>
                  </div>
                </>
              )}
          </section>
        )}

        <ConfirmDialog
          open={pendingAction !== null}
          title={
            pendingAction === "WRITE_OFF"
              ? "Confirmar baixa por incobrabilidade"
              : "Confirmar cancelamento de título"
          }
          description={
            pendingAction === "WRITE_OFF"
              ? `Esta ação é irreversível. O saldo restante de ${formatMoney(selectedReceivable?.outstandingAmount)} será baixado como incobrável. Motivo: "${actionReason.trim()}".`
              : `Esta ação é irreversível. O título a receber será cancelado preservando o histórico. Motivo: "${actionReason.trim()}".`
          }
          confirmLabel={pendingAction === "WRITE_OFF" ? "Confirmar baixa" : "Confirmar cancelamento"}
          tone={pendingAction === "WRITE_OFF" ? "warning" : "danger"}
          isLoading={isActionLoading}
          onConfirm={handleConfirmAction}
          onCancel={() => setPendingAction(null)}
        />

        <WhatsAppReminderModal
          open={reminderModalOpen}
          token={token}
          saleId={selectedReceivable?.saleId ?? null}
          initialReceivableId={selectedReceivable?.id ?? null}
          onClose={() => setReminderModalOpen(false)}
        />
      </main>
    </ProtectedRoute>
  );
}
