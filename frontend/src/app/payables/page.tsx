"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { getBusinessToday } from "@/lib/dashboard";
import { PaymentMethod } from "@/lib/sales";
import {
  AccountPayable,
  cancelPayable,
  fetchPayableById,
  fetchPayables,
  PayableStatus,
  recordPayablePayment,
} from "@/lib/expenses";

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

function payableStatusLabel(status: PayableStatus): string {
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
      return "Baixado";
    default:
      return status;
  }
}

function payableStatusBadgeClass(status: PayableStatus): string {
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

function paymentMethodLabel(method: PaymentMethod): string {
  switch (method) {
    case "PIX":
      return "PIX";
    case "BANK_TRANSFER":
      return "Transferência bancária";
    case "BOLETO":
      return "Boleto";
    case "CASH":
      return "Dinheiro";
    case "CREDIT_CARD":
      return "Cartão de crédito";
    case "DEBIT_CARD":
      return "Cartão de débito";
    default:
      return "Outro";
  }
}

export default function PayablesPage() {
  const { token, user } = useAuth();
  const canManage = Boolean(
    user?.roles.some((role) => role === "ADMINISTRATOR" || role === "SUPERUSER"),
  );

  const [payables, setPayables] = useState<AccountPayable[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | PayableStatus>("ALL");
  const [dueFrom, setDueFrom] = useState("");
  const [dueTo, setDueTo] = useState("");
  const [sort, setSort] = useState("dueDate,asc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedPayable, setSelectedPayable] = useState<AccountPayable | null>(null);
  const [paymentAmount, setPaymentAmount] = useState("");
  const [paymentDate, setPaymentDate] = useState("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentReference, setPaymentReference] = useState("");
  const [isPaying, setIsPaying] = useState(false);

  const [cancelReason, setCancelReason] = useState("");
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [isCancelling, setIsCancelling] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchPayables(token, {
      search,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      dueFrom: dueFrom || undefined,
      dueTo: dueTo || undefined,
      page,
      size: 20,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setPayables(result.content);
        setTotalElements(result.totalElements);
        setTotalPages(result.totalPages);
        setLoadError(null);
      })
      .catch((error) => {
        if (cancelled) return;
        setLoadError(extractAuthErrorMessage(error));
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token, canManage, search, statusFilter, dueFrom, dueTo, page, sort, refreshTick]);

  const handleSelectPayable = async (id: string) => {
    if (!token) return;
    try {
      const detail = await fetchPayableById(token, id);
      setSelectedPayable(detail);
      setPaymentAmount(detail.outstandingAmount);
      setPaymentDate(getBusinessToday());
      setPaymentReference("");
      setCancelReason("");
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  const handleRecordPayment = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedPayable) return;
    setIsPaying(true);
    try {
      const updated = await recordPayablePayment(token, selectedPayable.id, {
        amount: paymentAmount,
        paymentDate,
        method: paymentMethod,
        reference: paymentReference.trim() || null,
      });
      setSelectedPayable(updated);
      setPaymentAmount(updated.outstandingAmount);
      setPaymentReference("");
      toast.success("Pagamento registrado com sucesso.");
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsPaying(false);
    }
  };

  const handleRequestCancelPayable = (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedPayable || !cancelReason.trim()) return;
    setConfirmCancelOpen(true);
  };

  const handleCancelPayable = async () => {
    if (!token || !selectedPayable || !cancelReason.trim()) return;
    setIsCancelling(true);
    try {
      const updated = await cancelPayable(token, selectedPayable.id, cancelReason.trim());
      setSelectedPayable(updated);
      setCancelReason("");
      setConfirmCancelOpen(false);
      toast.success("Conta a pagar cancelada.");
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsCancelling(false);
    }
  };

  const canPaySelected =
    selectedPayable !== null &&
    (selectedPayable.persistedStatus === "OPEN" ||
      selectedPayable.persistedStatus === "PARTIALLY_PAID") &&
    Number(selectedPayable.outstandingAmount) > 0;

  const canCancelSelected =
    selectedPayable !== null &&
    selectedPayable.persistedStatus === "OPEN" &&
    Number(selectedPayable.allocatedAmount) === 0;

  return (
    <ProtectedRoute>
      <main id="main-content" className="mx-auto flex w-full max-w-6xl flex-1 flex-col gap-6 px-6 py-8">
        <header className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-200 pb-5">
          <div>
            <div className="flex items-center gap-2 text-xs text-zinc-500">
              <Link href="/" className="hover:underline">
                Início
              </Link>
              <span>/</span>
              <span>Contas a pagar</span>
            </div>
            <h1 className="mt-1 text-2xl font-semibold tracking-tight text-zinc-900">
              Contas a pagar
            </h1>
          </div>
          <div className="flex items-center gap-3">
            <Link
              href="/expenses"
              className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800"
            >
              Ir para Despesas
            </Link>
            <UserNav />
          </div>
        </header>

        {!canManage ? (
          <section className="rounded-lg border border-amber-200 bg-amber-50 p-6 text-sm text-amber-900">
            Você não possui permissão para gerenciar contas a pagar.
          </section>
        ) : (
          <>
            <section className="rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
              <div className="grid grid-cols-1 gap-3 md:grid-cols-5">
                <input
                  type="text"
                  value={search}
                  onChange={(e) => {
                    setSearch(e.target.value);
                    setPage(0);
                  }}
                  placeholder="Buscar por descrição, categoria ou fornecedor..."
                  className="md:col-span-2 rounded-md border border-zinc-300 px-3 py-2 text-sm"
                />
                <select
                  value={statusFilter}
                  onChange={(e) => {
                    setStatusFilter(e.target.value as "ALL" | PayableStatus);
                    setPage(0);
                  }}
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                >
                  <option value="ALL">Todos os status</option>
                  <option value="OPEN">Em aberto</option>
                  <option value="PARTIALLY_PAID">Parcialmente pago</option>
                  <option value="PAID">Pago</option>
                  <option value="OVERDUE">Vencido</option>
                  <option value="CANCELLED">Cancelado</option>
                </select>
                <input
                  type="date"
                  value={dueFrom}
                  onChange={(e) => {
                    setDueFrom(e.target.value);
                    setPage(0);
                  }}
                  title="Vencimento inicial"
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                />
                <input
                  type="date"
                  value={dueTo}
                  onChange={(e) => {
                    setDueTo(e.target.value);
                    setPage(0);
                  }}
                  title="Vencimento final"
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                />
              </div>
              <div className="mt-3 flex items-center justify-between text-xs text-zinc-500">
                <span>{totalElements} título(s) encontrado(s)</span>
                <select
                  value={sort}
                  onChange={(e) => setSort(e.target.value)}
                  className="rounded-md border border-zinc-300 px-2 py-1 text-xs text-zinc-700"
                >
                  <option value="dueDate,asc">Vencimento (mais próximo)</option>
                  <option value="dueDate,desc">Vencimento (mais distante)</option>
                  <option value="outstandingAmount,desc">Maior saldo em aberto</option>
                </select>
              </div>

              {loadError && (
                <div className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
                  {loadError}
                </div>
              )}

              {isLoading ? (
                <p className="py-10 text-center text-sm text-zinc-500">
                  Carregando contas a pagar...
                </p>
              ) : payables.length === 0 ? (
                <p className="py-10 text-center text-sm text-zinc-500">
                  Nenhuma conta a pagar encontrada.
                </p>
              ) : (
                <div className="mt-4 overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                      <tr>
                        <th className="py-2 pr-3">Despesa</th>
                        <th className="py-2 pr-3">Fornecedor</th>
                        <th className="py-2 pr-3">Parcela</th>
                        <th className="py-2 pr-3">Vencimento</th>
                        <th className="py-2 pr-3 text-right">Valor</th>
                        <th className="py-2 pr-3 text-right">Saldo</th>
                        <th className="py-2 pr-3">Status</th>
                        <th className="py-2 text-right">Ações</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-zinc-100">
                      {payables.map((payable) => (
                        <tr key={payable.id} className="hover:bg-zinc-50">
                          <td className="py-3 pr-3">
                            <div className="font-medium text-zinc-900">
                              {payable.expenseDescription}
                            </div>
                            <div className="text-xs text-zinc-500">{payable.categoryName}</div>
                          </td>
                          <td className="py-3 pr-3 text-zinc-700">{payable.supplierName}</td>
                          <td className="py-3 pr-3 text-zinc-600">
                            {payable.installmentNumber}/{payable.installmentCount}
                          </td>
                          <td className="py-3 pr-3 text-zinc-700">
                            {formatDate(payable.dueDate)}
                          </td>
                          <td className="py-3 pr-3 text-right text-zinc-700">
                            {formatMoney(payable.originalAmount)}
                          </td>
                          <td className="py-3 pr-3 text-right font-medium text-zinc-900">
                            {formatMoney(payable.outstandingAmount)}
                          </td>
                          <td className="py-3 pr-3">
                            <span
                              className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${payableStatusBadgeClass(payable.status)}`}
                            >
                              {payableStatusLabel(payable.status)}
                            </span>
                          </td>
                          <td className="py-3 text-right">
                            <button
                              type="button"
                              onClick={() => handleSelectPayable(payable.id)}
                              className="rounded-md border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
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

              {totalPages > 1 && (
                <div className="mt-4 flex items-center justify-between border-t border-zinc-100 pt-3 text-xs">
                  <button
                    type="button"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="rounded border border-zinc-300 px-3 py-1 disabled:opacity-40"
                  >
                    Anterior
                  </button>
                  <span>
                    Página {page + 1} de {totalPages}
                  </span>
                  <button
                    type="button"
                    disabled={page + 1 >= totalPages}
                    onClick={() => setPage((p) => p + 1)}
                    className="rounded border border-zinc-300 px-3 py-1 disabled:opacity-40"
                  >
                    Próxima
                  </button>
                </div>
              )}
            </section>

            {selectedPayable && (
              <section className="rounded-lg border border-zinc-300 bg-white p-6 shadow-sm">
                <div className="flex flex-wrap items-start justify-between gap-4 border-b border-zinc-200 pb-4">
                  <div>
                    <h2 className="text-lg font-semibold text-zinc-900">
                      {selectedPayable.expenseDescription} (Parcela{" "}
                      {selectedPayable.installmentNumber}/{selectedPayable.installmentCount})
                    </h2>
                    <p className="text-sm text-zinc-600">
                      {selectedPayable.categoryName} · {selectedPayable.supplierName} · Vencimento:{" "}
                      {formatDate(selectedPayable.dueDate)}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => setSelectedPayable(null)}
                    className="rounded-md border border-zinc-300 px-3 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                  >
                    Fechar
                  </button>
                </div>

                <div className="mt-4 grid grid-cols-2 gap-4 text-sm md:grid-cols-4">
                  <div>
                    <p className="text-xs text-zinc-500">Valor original</p>
                    <p className="font-semibold text-zinc-900">
                      {formatMoney(selectedPayable.originalAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Total pago</p>
                    <p className="font-semibold text-emerald-700">
                      {formatMoney(selectedPayable.allocatedAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Saldo restante</p>
                    <p className="font-semibold text-amber-800">
                      {formatMoney(selectedPayable.outstandingAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Status</p>
                    <span
                      className={`mt-1 inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${payableStatusBadgeClass(selectedPayable.status)}`}
                    >
                      {payableStatusLabel(selectedPayable.status)}
                    </span>
                  </div>
                </div>

                {selectedPayable.status === "CANCELLED" && (
                  <p className="mt-3 rounded bg-red-50 p-3 text-xs text-red-800">
                    <strong>Cancelado:</strong> {selectedPayable.cancellationReason}
                  </p>
                )}

                {canPaySelected && (
                  <form
                    onSubmit={handleRecordPayment}
                    className="mt-6 rounded-md border border-zinc-200 bg-zinc-50 p-4"
                  >
                    <h3 className="text-sm font-semibold text-zinc-900">Registrar pagamento</h3>
                    <div className="mt-3 grid grid-cols-1 gap-3 md:grid-cols-4">
                      <div>
                        <label className="text-xs font-medium text-zinc-700">Valor (R$) *</label>
                        <input
                          type="number"
                          step="0.01"
                          min="0.01"
                          max={selectedPayable.outstandingAmount}
                          required
                          value={paymentAmount}
                          onChange={(e) => setPaymentAmount(e.target.value)}
                          className={INPUT_CLASS}
                        />
                      </div>
                      <div>
                        <label className="text-xs font-medium text-zinc-700">Data *</label>
                        <input
                          type="date"
                          required
                          value={paymentDate}
                          onChange={(e) => setPaymentDate(e.target.value)}
                          className={INPUT_CLASS}
                        />
                      </div>
                      <div>
                        <label className="text-xs font-medium text-zinc-700">Forma *</label>
                        <select
                          value={paymentMethod}
                          onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                          className={INPUT_CLASS}
                        >
                          <option value="PIX">PIX</option>
                          <option value="BANK_TRANSFER">Transferência bancária</option>
                          <option value="BOLETO">Boleto</option>
                          <option value="CASH">Dinheiro</option>
                          <option value="CREDIT_CARD">Cartão de crédito</option>
                          <option value="DEBIT_CARD">Cartão de débito</option>
                          <option value="OTHER">Outro</option>
                        </select>
                      </div>
                      <div>
                        <label className="text-xs font-medium text-zinc-700">Referência</label>
                        <input
                          type="text"
                          maxLength={255}
                          value={paymentReference}
                          onChange={(e) => setPaymentReference(e.target.value)}
                          placeholder="Comprovante / NSU"
                          className={INPUT_CLASS}
                        />
                      </div>
                    </div>
                    <div className="mt-3 flex justify-end">
                      <button
                        type="submit"
                        disabled={isPaying}
                        className="rounded-md bg-emerald-700 px-4 py-2 text-xs font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
                      >
                        {isPaying ? "Registrando..." : "Confirmar pagamento"}
                      </button>
                    </div>
                  </form>
                )}

                <div className="mt-6">
                  <h3 className="text-sm font-semibold text-zinc-900">
                    Histórico de pagamentos ({selectedPayable.paymentHistory.length})
                  </h3>
                  {selectedPayable.paymentHistory.length === 0 ? (
                    <p className="mt-2 text-xs text-zinc-500">
                      Nenhum pagamento registrado para esta conta.
                    </p>
                  ) : (
                    <div className="mt-2 overflow-x-auto">
                      <table className="w-full text-left text-xs">
                        <thead className="border-b border-zinc-200 text-zinc-500">
                          <tr>
                            <th className="py-2 pr-3">Data</th>
                            <th className="py-2 pr-3">Forma</th>
                            <th className="py-2 pr-3">Referência</th>
                            <th className="py-2 text-right">Valor</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-zinc-100">
                          {selectedPayable.paymentHistory.map((item) => (
                            <tr key={item.id}>
                              <td className="py-2 pr-3">{formatDate(item.paymentDate)}</td>
                              <td className="py-2 pr-3">{paymentMethodLabel(item.method)}</td>
                              <td className="py-2 pr-3 text-zinc-600">{item.reference || "—"}</td>
                              <td className="py-2 text-right font-medium text-emerald-700">
                                {formatMoney(item.amount)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>

                {canCancelSelected && (
                  <form
                    onSubmit={handleRequestCancelPayable}
                    className="mt-6 border-t border-zinc-200 pt-5"
                  >
                    <h3 className="text-sm font-semibold text-red-800">Cancelar título</h3>
                    <div className="mt-2 flex flex-wrap gap-2">
                      <input
                        type="text"
                        required
                        value={cancelReason}
                        onChange={(e) => setCancelReason(e.target.value)}
                        placeholder="Motivo do cancelamento"
                        className="flex-1 rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                      />
                      <button
                        type="submit"
                        disabled={isCancelling || !cancelReason.trim()}
                        className="rounded-md bg-red-700 px-4 py-1.5 text-xs font-medium text-white hover:bg-red-800 disabled:opacity-50"
                      >
                        {isCancelling ? "Cancelando..." : "Confirmar cancelamento"}
                      </button>
                    </div>
                  </form>
                )}
              </section>
            )}
          </>
        )}

        <ConfirmDialog
          open={confirmCancelOpen}
          title="Cancelar conta a pagar"
          description={`Esta ação é irreversível. O título "${selectedPayable?.expenseDescription ?? ""}" será cancelado preservando o histórico. Motivo: "${cancelReason.trim()}".`}
          confirmLabel="Confirmar cancelamento"
          tone="danger"
          isLoading={isCancelling}
          onConfirm={handleCancelPayable}
          onCancel={() => setConfirmCancelOpen(false)}
        />
      </main>
    </ProtectedRoute>
  );
}
