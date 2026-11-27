"use client";

import React, { useCallback, useEffect, useState } from "react";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { getBusinessToday } from "@/lib/dashboard";
import { AccountPayable, fetchPayables } from "@/lib/expenses";
import {
  BalanceReconciliation,
  CashAccount,
  CashAccountPayload,
  CashAccountType,
  createCashAccount,
  deactivateCashAccount,
  fetchBalanceReconciliation,
  fetchCashAccounts,
  fetchPayments,
  PaymentDirection,
  PaymentRecord,
  postPayment,
  refundPayment,
  reversePayment,
  updateCashAccount,
} from "@/lib/payments";
import {
  AccountReceivable,
  fetchReceivables,
  PaymentMethod,
  PaymentStatus,
} from "@/lib/sales";

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-zinc-900";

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

function directionLabel(direction: PaymentDirection): string {
  return direction === "RECEIPT" ? "Recebimento" : "Pagamento";
}

function paymentStatusLabel(status: PaymentStatus): string {
  return status === "REVERSED" ? "Estornado" : "Postado";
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

function channelTypeLabel(type: CashAccountType): string {
  switch (type) {
    case "CASH_BOX":
      return "Caixa físico";
    case "BANK_ACCOUNT":
      return "Conta bancária";
    case "PIX_ACCOUNT":
      return "Conta PIX";
    case "CARD_CLEARING":
      return "Adquirente / Cartão";
    default:
      return "Outro";
  }
}

const EMPTY_ACCOUNT_FORM: CashAccountPayload = {
  name: "",
  channelType: "BANK_ACCOUNT",
  bankName: "",
  branchNumber: "",
  accountNumber: "",
  pixKey: "",
  openingBalance: "0.00",
};

function generateIdempotencyKey(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `pmt-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export default function PaymentsPage() {
  const { token, user } = useAuth();
  const canManage = Boolean(
    user?.roles.some((role) => role === "ADMINISTRATOR" || role === "SUPERUSER"),
  );

  const [activeTab, setActiveTab] = useState<"PAYMENTS" | "ACCOUNTS">("PAYMENTS");

  // Payments list state
  const [payments, setPayments] = useState<PaymentRecord[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [directionFilter, setDirectionFilter] = useState<"ALL" | PaymentDirection>("ALL");
  const [statusFilter, setStatusFilter] = useState<"ALL" | PaymentStatus>("ALL");
  const [methodFilter, setMethodFilter] = useState<"ALL" | PaymentMethod>("ALL");
  const [cashAccountFilter, setCashAccountFilter] = useState("");
  const [dateFrom, setDateFrom] = useState("");
  const [dateTo, setDateTo] = useState("");
  const [sort, setSort] = useState("paymentDate,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  // Reference data
  const [cashAccounts, setCashAccounts] = useState<CashAccount[]>([]);
  const [reconciliation, setReconciliation] = useState<BalanceReconciliation | null>(null);
  const [openReceivables, setOpenReceivables] = useState<AccountReceivable[]>([]);
  const [openPayables, setOpenPayables] = useState<AccountPayable[]>([]);

  // Post payment modal state
  const [isPostOpen, setIsPostOpen] = useState(false);
  const [postDirection, setPostDirection] = useState<PaymentDirection>("RECEIPT");
  const [selectedObligationId, setSelectedObligationId] = useState("");
  const [postAmount, setPostAmount] = useState("");
  const [postDate, setPostDate] = useState("");
  const [postMethod, setPostMethod] = useState<PaymentMethod>("PIX");
  const [postCashAccountId, setPostCashAccountId] = useState("");
  const [postReference, setPostReference] = useState("");
  const [postValidationError, setPostValidationError] = useState<string | null>(null);
  const [isPosting, setIsPosting] = useState(false);

  // Selected payment detail & reverse/refund state
  const [selectedPayment, setSelectedPayment] = useState<PaymentRecord | null>(null);
  const [reverseReason, setReverseReason] = useState("");
  const [confirmReverseOpen, setConfirmReverseOpen] = useState(false);
  const [isReversing, setIsReversing] = useState(false);

  const [refundAmount, setRefundAmount] = useState("");
  const [refundReason, setRefundReason] = useState("");
  const [refundMethod, setRefundMethod] = useState<PaymentMethod>("PIX");
  const [confirmRefundOpen, setConfirmRefundOpen] = useState(false);
  const [isRefunding, setIsRefunding] = useState(false);

  // Cash account modal & deactivate state
  const [isAccountFormOpen, setIsAccountFormOpen] = useState(false);
  const [editingAccount, setEditingAccount] = useState<CashAccount | null>(null);
  const [accountForm, setAccountForm] = useState<CashAccountPayload>(EMPTY_ACCOUNT_FORM);
  const [isSavingAccount, setIsSavingAccount] = useState(false);
  const [accountToDeactivate, setAccountToDeactivate] = useState<CashAccount | null>(null);
  const [isDeactivatingAccount, setIsDeactivatingAccount] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((tick) => tick + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    Promise.all([fetchCashAccounts(token), fetchBalanceReconciliation(token)])
      .then(([accounts, rec]) => {
        if (cancelled) return;
        setCashAccounts(accounts);
        setReconciliation(rec);
      })
      .catch(() => {
        // Handled cleanly if primary request also fails
      });

    return () => {
      cancelled = true;
    };
  }, [token, canManage, refreshTick]);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchPayments(token, {
      direction: directionFilter === "ALL" ? undefined : directionFilter,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      method: methodFilter === "ALL" ? undefined : methodFilter,
      cashAccountId: cashAccountFilter || undefined,
      dateFrom: dateFrom || undefined,
      dateTo: dateTo || undefined,
      page,
      size: 10,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setPayments(result.content);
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
  }, [
    token,
    canManage,
    directionFilter,
    statusFilter,
    methodFilter,
    cashAccountFilter,
    dateFrom,
    dateTo,
    page,
    sort,
    refreshTick,
  ]);

  const openPostModal = async () => {
    setPostDirection("RECEIPT");
    setSelectedObligationId("");
    setPostAmount("");
    setPostDate(getBusinessToday());
    setPostMethod("PIX");
    const defaultAccount = cashAccounts.find((account) => account.active);
    setPostCashAccountId(defaultAccount?.id ?? "");
    setPostReference("");
    setPostValidationError(null);
    setIsPostOpen(true);

    if (!token) return;
    try {
      const [recPage, payPage] = await Promise.all([
        fetchReceivables(token, { page: 0, size: 100, sort: "dueDate,asc" }),
        fetchPayables(token, { page: 0, size: 100, sort: "dueDate,asc" }),
      ]);
      setOpenReceivables(
        recPage.content.filter(
          (item) =>
            item.status === "OPEN" ||
            item.status === "PARTIALLY_PAID" ||
            item.status === "OVERDUE",
        ),
      );
      setOpenPayables(
        payPage.content.filter(
          (item) =>
            item.status === "OPEN" ||
            item.status === "PARTIALLY_PAID" ||
            item.status === "OVERDUE",
        ),
      );
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  const handleObligationChange = (id: string) => {
    setSelectedObligationId(id);
    setPostValidationError(null);
    if (postDirection === "RECEIPT") {
      const target = openReceivables.find((item) => item.id === id);
      if (target) setPostAmount(target.outstandingAmount);
    } else {
      const target = openPayables.find((item) => item.id === id);
      if (target) setPostAmount(target.outstandingAmount);
    }
  };

  const handlePostPayment = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token) return;

    if (!selectedObligationId) {
      setPostValidationError("Selecione o título a receber ou a pagar para alocar o pagamento.");
      return;
    }

    const numericAmount = Number(postAmount);
    if (!postAmount || Number.isNaN(numericAmount) || numericAmount <= 0) {
      setPostValidationError("Informe um valor de pagamento maior que zero.");
      return;
    }

    const targetOutstanding =
      postDirection === "RECEIPT"
        ? Number(openReceivables.find((r) => r.id === selectedObligationId)?.outstandingAmount ?? 0)
        : Number(openPayables.find((p) => p.id === selectedObligationId)?.outstandingAmount ?? 0);

    if (targetOutstanding > 0 && numericAmount > targetOutstanding) {
      setPostValidationError(
        `O valor não pode exceder o saldo em aberto (${formatMoney(String(targetOutstanding))}).`,
      );
      return;
    }

    setPostValidationError(null);
    setIsPosting(true);
    try {
      await postPayment(
        token,
        {
          direction: postDirection,
          amount: postAmount.trim(),
          paymentDate: postDate,
          method: postMethod,
          cashAccountId: postCashAccountId || null,
          reference: postReference.trim() || null,
          allocations: [
            postDirection === "RECEIPT"
              ? { receivableId: selectedObligationId, amount: postAmount.trim() }
              : { payableId: selectedObligationId, amount: postAmount.trim() },
          ],
        },
        generateIdempotencyKey(),
      );
      toast.success("Pagamento registrado com sucesso.");
      setIsPostOpen(false);
      triggerReload();
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsPosting(false);
    }
  };

  const handleConfirmReverse = async () => {
    if (!token || !selectedPayment || !reverseReason.trim()) return;
    setIsReversing(true);
    try {
      const updated = await reversePayment(
        token,
        selectedPayment.id,
        reverseReason.trim(),
        getBusinessToday(),
        generateIdempotencyKey(),
      );
      setSelectedPayment(updated);
      setReverseReason("");
      setConfirmReverseOpen(false);
      toast.success("Pagamento estornado com sucesso. O saldo foi restaurado.");
      triggerReload();
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsReversing(false);
    }
  };

  const handleConfirmRefund = async () => {
    if (!token || !selectedPayment || !refundReason.trim() || !refundAmount.trim()) return;
    setIsRefunding(true);
    try {
      await refundPayment(
        token,
        selectedPayment.id,
        {
          amount: refundAmount.trim(),
          paymentDate: getBusinessToday(),
          method: refundMethod,
          cashAccountId: selectedPayment.cashAccountId,
          reason: refundReason.trim(),
        },
        generateIdempotencyKey(),
      );
      setRefundAmount("");
      setRefundReason("");
      setConfirmRefundOpen(false);
      setSelectedPayment(null);
      toast.success("Reembolso registrado com sucesso.");
      triggerReload();
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsRefunding(false);
    }
  };

  const openCreateAccountModal = () => {
    setEditingAccount(null);
    setAccountForm(EMPTY_ACCOUNT_FORM);
    setIsAccountFormOpen(true);
  };

  const openEditAccountModal = (account: CashAccount) => {
    setEditingAccount(account);
    setAccountForm({
      name: account.name,
      channelType: account.channelType,
      bankName: account.bankName ?? "",
      branchNumber: account.branchNumber ?? "",
      accountNumber: account.accountNumber ?? "",
      pixKey: account.pixKey ?? "",
      openingBalance: account.openingBalance,
    });
    setIsAccountFormOpen(true);
  };

  const handleSaveAccount = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token) return;
    setIsSavingAccount(true);
    try {
      const payload: CashAccountPayload = {
        name: accountForm.name.trim(),
        channelType: accountForm.channelType,
        bankName: accountForm.bankName?.trim() || null,
        branchNumber: accountForm.branchNumber?.trim() || null,
        accountNumber: accountForm.accountNumber?.trim() || null,
        pixKey: accountForm.pixKey?.trim() || null,
        openingBalance: accountForm.openingBalance?.trim() || "0.00",
      };
      if (editingAccount) {
        await updateCashAccount(token, editingAccount.id, payload);
        toast.success("Conta de caixa atualizada.");
      } else {
        await createCashAccount(token, payload);
        toast.success("Conta de caixa criada.");
      }
      setIsAccountFormOpen(false);
      triggerReload();
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsSavingAccount(false);
    }
  };

  const handleConfirmDeactivateAccount = async () => {
    if (!token || !accountToDeactivate) return;
    setIsDeactivatingAccount(true);
    try {
      await deactivateCashAccount(token, accountToDeactivate.id);
      toast.success("Conta de caixa desativada.");
      setAccountToDeactivate(null);
      triggerReload();
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsDeactivatingAccount(false);
    }
  };

  return (
    <ProtectedRoute>
      <main
        id="main-content"
        className="mx-auto flex w-full min-w-0 max-w-7xl flex-1 flex-col gap-6 overflow-x-clip px-4 py-8 sm:px-6 lg:px-8"
      >
        <header className="flex flex-col gap-4 border-b border-zinc-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <p className="text-sm font-medium uppercase tracking-wide text-zinc-500">
              Fluxo financeiro
            </p>
            <h1 className="mt-1 text-3xl font-semibold tracking-tight text-zinc-950">
              Pagamentos e contas de caixa
            </h1>
            <p className="mt-2 text-sm text-zinc-600">
              Registre recebimentos, pagamentos, estornos e gerencie contas de caixa.
            </p>
          </div>
          <UserNav />
        </header>

        {!canManage ? (
          <section
            role="status"
            className="rounded-xl border border-amber-200 bg-amber-50 p-5 text-sm text-amber-900"
          >
            A gestão de pagamentos e contas de caixa está disponível para administradores.
          </section>
        ) : (
          <>
            {reconciliation && (
              <section
                aria-label="Status de reconciliação"
                className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border p-4 text-sm ${
                  reconciliation.balanced
                    ? "border-emerald-200 bg-emerald-50 text-emerald-900"
                    : "border-amber-200 bg-amber-50 text-amber-900"
                }`}
              >
                <div>
                  <strong>
                    {reconciliation.balanced
                      ? "Saldos conciliados"
                      : "Divergências encontradas na reconciliação"}
                  </strong>{" "}
                  — Recebíveis em aberto:{" "}
                  {formatMoney(reconciliation.totalReceivableOutstanding)} · Pagáveis em aberto:{" "}
                  {formatMoney(reconciliation.totalPayableOutstanding)}
                </div>
                <span className="text-xs opacity-80">
                  {reconciliation.receivablesChecked} recebíveis · {reconciliation.payablesChecked}{" "}
                  pagáveis verificados
                </span>
              </section>
            )}

            <div className="flex flex-wrap items-center justify-between gap-3">
              <div role="tablist" aria-label="Seções de pagamentos" className="flex gap-2">
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeTab === "PAYMENTS"}
                  onClick={() => setActiveTab("PAYMENTS")}
                  className={`rounded-md px-4 py-2 text-sm font-medium transition-colors ${
                    activeTab === "PAYMENTS"
                      ? "bg-zinc-900 text-white"
                      : "border border-zinc-300 bg-white text-zinc-700 hover:bg-zinc-50"
                  }`}
                >
                  Lançamentos ({totalElements})
                </button>
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeTab === "ACCOUNTS"}
                  onClick={() => setActiveTab("ACCOUNTS")}
                  className={`rounded-md px-4 py-2 text-sm font-medium transition-colors ${
                    activeTab === "ACCOUNTS"
                      ? "bg-zinc-900 text-white"
                      : "border border-zinc-300 bg-white text-zinc-700 hover:bg-zinc-50"
                  }`}
                >
                  Contas de caixa ({cashAccounts.length})
                </button>
              </div>

              {activeTab === "PAYMENTS" ? (
                <button
                  type="button"
                  onClick={() => void openPostModal()}
                  className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
                >
                  + Registrar pagamento
                </button>
              ) : (
                <button
                  type="button"
                  onClick={openCreateAccountModal}
                  className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
                >
                  + Nova conta de caixa
                </button>
              )}
            </div>

            {activeTab === "PAYMENTS" ? (
              <>
                <section
                  aria-label="Filtros de pagamentos"
                  className="grid gap-3 rounded-xl border border-zinc-200 bg-white p-4 sm:grid-cols-2 lg:grid-cols-4"
                >
                  <label className="text-xs font-medium text-zinc-600">
                    Direção
                    <select
                      value={directionFilter}
                      onChange={(e) => {
                        setDirectionFilter(e.target.value as "ALL" | PaymentDirection);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    >
                      <option value="ALL">Todas</option>
                      <option value="RECEIPT">Recebimentos</option>
                      <option value="DISBURSEMENT">Pagamentos</option>
                    </select>
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Status
                    <select
                      value={statusFilter}
                      onChange={(e) => {
                        setStatusFilter(e.target.value as "ALL" | PaymentStatus);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    >
                      <option value="ALL">Todos</option>
                      <option value="POSTED">Postados</option>
                      <option value="REVERSED">Estornados</option>
                    </select>
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Método
                    <select
                      value={methodFilter}
                      onChange={(e) => {
                        setMethodFilter(e.target.value as "ALL" | PaymentMethod);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    >
                      <option value="ALL">Todos</option>
                      <option value="PIX">PIX</option>
                      <option value="BANK_TRANSFER">Transferência bancária</option>
                      <option value="BOLETO">Boleto</option>
                      <option value="CASH">Dinheiro</option>
                      <option value="CREDIT_CARD">Cartão de crédito</option>
                      <option value="DEBIT_CARD">Cartão de débito</option>
                      <option value="OTHER">Outro</option>
                    </select>
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Conta de caixa
                    <select
                      value={cashAccountFilter}
                      onChange={(e) => {
                        setCashAccountFilter(e.target.value);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    >
                      <option value="">Todas</option>
                      {cashAccounts.map((account) => (
                        <option key={account.id} value={account.id}>
                          {account.name}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Data inicial
                    <input
                      type="date"
                      value={dateFrom}
                      onChange={(e) => {
                        setDateFrom(e.target.value);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    />
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Data final
                    <input
                      type="date"
                      value={dateTo}
                      onChange={(e) => {
                        setDateTo(e.target.value);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    />
                  </label>
                  <label className="text-xs font-medium text-zinc-600">
                    Ordenar por
                    <select
                      value={sort}
                      onChange={(e) => {
                        setSort(e.target.value);
                        setPage(0);
                      }}
                      className={INPUT_CLASS}
                    >
                      <option value="paymentDate,desc">Data (mais recente)</option>
                      <option value="paymentDate,asc">Data (mais antiga)</option>
                      <option value="amount,desc">Valor (maior primeiro)</option>
                      <option value="amount,asc">Valor (menor primeiro)</option>
                      <option value="createdAt,desc">Criação (mais recente)</option>
                    </select>
                  </label>
                  <div className="flex items-end">
                    <button
                      type="button"
                      onClick={() => {
                        setDirectionFilter("ALL");
                        setStatusFilter("ALL");
                        setMethodFilter("ALL");
                        setCashAccountFilter("");
                        setDateFrom("");
                        setDateTo("");
                        setSort("paymentDate,desc");
                        setPage(0);
                      }}
                      className="w-full rounded-md border border-zinc-300 px-3 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                    >
                      Limpar filtros
                    </button>
                  </div>
                </section>

                <section className="min-w-0 overflow-hidden rounded-xl border border-zinc-200 bg-white shadow-sm">
                  {isLoading ? (
                    <div role="status" aria-live="polite" className="p-8 text-center text-sm text-zinc-500">
                      Carregando pagamentos...
                    </div>
                  ) : loadError ? (
                    <div role="alert" className="p-6 text-sm text-red-700">
                      <p>Não foi possível carregar os pagamentos: {loadError}</p>
                      <button
                        type="button"
                        onClick={triggerReload}
                        className="mt-3 rounded-md border border-red-300 px-3 py-1.5 font-medium hover:bg-red-50"
                      >
                        Tentar novamente
                      </button>
                    </div>
                  ) : payments.length === 0 ? (
                    <div className="p-8 text-center text-sm text-zinc-500">
                      Nenhum pagamento encontrado para os filtros aplicados.
                    </div>
                  ) : (
                    <>
                      <div className="overflow-x-auto">
                        <table className="w-full text-left text-sm">
                          <thead className="border-b border-zinc-200 bg-zinc-50 text-xs uppercase text-zinc-500">
                            <tr>
                              <th className="px-4 py-3 font-medium">Data</th>
                              <th className="px-4 py-3 font-medium">Tipo</th>
                              <th className="px-4 py-3 font-medium">Método</th>
                              <th className="px-4 py-3 font-medium">Conta</th>
                              <th className="px-4 py-3 font-medium">Referência</th>
                              <th className="px-4 py-3 text-right font-medium">Valor</th>
                              <th className="px-4 py-3 font-medium">Status</th>
                              <th className="px-4 py-3 text-right font-medium">Ações</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-zinc-200">
                            {payments.map((payment) => (
                              <tr key={payment.id} className="hover:bg-zinc-50">
                                <td className="whitespace-nowrap px-4 py-3 text-zinc-800">
                                  {formatDate(payment.paymentDate)}
                                </td>
                                <td className="whitespace-nowrap px-4 py-3">
                                  <span
                                    className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                                      payment.direction === "RECEIPT"
                                        ? "bg-emerald-50 text-emerald-700"
                                        : "bg-amber-50 text-amber-800"
                                    }`}
                                  >
                                    {directionLabel(payment.direction)}
                                    {payment.refund ? " (Reembolso)" : ""}
                                  </span>
                                </td>
                                <td className="whitespace-nowrap px-4 py-3 text-zinc-700">
                                  {paymentMethodLabel(payment.method)}
                                </td>
                                <td className="whitespace-nowrap px-4 py-3 text-zinc-700">
                                  {payment.cashAccountName ?? "—"}
                                </td>
                                <td className="max-w-[180px] truncate px-4 py-3 text-zinc-600">
                                  {payment.reference ?? "—"}
                                </td>
                                <td className="whitespace-nowrap px-4 py-3 text-right font-semibold text-zinc-900">
                                  {formatMoney(payment.amount)}
                                </td>
                                <td className="whitespace-nowrap px-4 py-3">
                                  <span
                                    className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                                      payment.status === "POSTED"
                                        ? "bg-blue-50 text-blue-700"
                                        : "bg-zinc-100 text-zinc-600"
                                    }`}
                                  >
                                    {paymentStatusLabel(payment.status)}
                                  </span>
                                </td>
                                <td className="whitespace-nowrap px-4 py-3 text-right">
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setSelectedPayment(payment);
                                      setReverseReason("");
                                      setRefundAmount(payment.amount);
                                      setRefundReason("");
                                      setRefundMethod(payment.method);
                                    }}
                                    className="rounded-md border border-zinc-300 px-3 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                                  >
                                    Detalhes
                                  </button>
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>

                      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-zinc-200 px-4 py-3 text-xs text-zinc-600">
                        <span>
                          Mostrando página {page + 1} de {Math.max(1, totalPages)} ({totalElements}{" "}
                          registros)
                        </span>
                        <div className="flex gap-2">
                          <button
                            type="button"
                            disabled={page === 0}
                            onClick={() => setPage((p) => Math.max(0, p - 1))}
                            className="rounded-md border border-zinc-300 px-3 py-1.5 font-medium disabled:opacity-40"
                          >
                            Anterior
                          </button>
                          <button
                            type="button"
                            disabled={page + 1 >= totalPages}
                            onClick={() => setPage((p) => p + 1)}
                            className="rounded-md border border-zinc-300 px-3 py-1.5 font-medium disabled:opacity-40"
                          >
                            Próxima
                          </button>
                        </div>
                      </div>
                    </>
                  )}
                </section>
              </>
            ) : (
              <section className="overflow-hidden rounded-xl border border-zinc-200 bg-white shadow-sm">
                {cashAccounts.length === 0 ? (
                  <div className="p-8 text-center text-sm text-zinc-500">
                    Nenhuma conta de caixa cadastrada.
                  </div>
                ) : (
                  <div className="overflow-x-auto">
                    <table className="w-full text-left text-sm">
                      <thead className="border-b border-zinc-200 bg-zinc-50 text-xs uppercase text-zinc-500">
                        <tr>
                          <th className="px-4 py-3 font-medium">Nome</th>
                          <th className="px-4 py-3 font-medium">Canal</th>
                          <th className="px-4 py-3 font-medium">Banco / PIX</th>
                          <th className="px-4 py-3 text-right font-medium">Saldo de abertura</th>
                          <th className="px-4 py-3 font-medium">Status</th>
                          <th className="px-4 py-3 text-right font-medium">Ações</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-zinc-200">
                        {cashAccounts.map((account) => (
                          <tr key={account.id} className="hover:bg-zinc-50">
                            <td className="px-4 py-3 font-medium text-zinc-900">{account.name}</td>
                            <td className="px-4 py-3 text-zinc-700">
                              {channelTypeLabel(account.channelType)}
                            </td>
                            <td className="px-4 py-3 text-zinc-600">
                              {account.bankName || account.pixKey || "—"}
                            </td>
                            <td className="px-4 py-3 text-right font-medium text-zinc-900">
                              {formatMoney(account.openingBalance)}
                            </td>
                            <td className="px-4 py-3">
                              <span
                                className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                                  account.active
                                    ? "bg-emerald-50 text-emerald-700"
                                    : "bg-zinc-100 text-zinc-600"
                                }`}
                              >
                                {account.active ? "Ativa" : "Inativa"}
                              </span>
                            </td>
                            <td className="whitespace-nowrap px-4 py-3 text-right">
                              <div className="inline-flex gap-2">
                                <button
                                  type="button"
                                  onClick={() => openEditAccountModal(account)}
                                  className="rounded-md border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                                >
                                  Editar
                                </button>
                                {account.active && (
                                  <button
                                    type="button"
                                    onClick={() => setAccountToDeactivate(account)}
                                    className="rounded-md border border-red-200 px-2.5 py-1 text-xs font-medium text-red-700 hover:bg-red-50"
                                  >
                                    Desativar
                                  </button>
                                )}
                              </div>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>
            )}
          </>
        )}

        {/* Post Payment Modal */}
        {isPostOpen && (
          <div className="fixed inset-0 z-40 flex items-center justify-center bg-zinc-950/50 p-4">
            <div
              role="dialog"
              aria-modal="true"
              aria-labelledby="post-payment-title"
              className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-xl border border-zinc-200 bg-white p-6 shadow-xl"
            >
              <div className="flex items-center justify-between border-b border-zinc-200 pb-3">
                <h2 id="post-payment-title" className="text-lg font-semibold text-zinc-950">
                  Registrar pagamento
                </h2>
                <button
                  type="button"
                  onClick={() => setIsPostOpen(false)}
                  className="rounded-md px-2 py-1 text-sm text-zinc-500 hover:bg-zinc-100"
                >
                  Fechar
                </button>
              </div>

              <form onSubmit={handlePostPayment} className="mt-4 space-y-4">
                <label className="block text-sm font-medium text-zinc-700">
                  Direção
                  <select
                    value={postDirection}
                    onChange={(e) => {
                      setPostDirection(e.target.value as PaymentDirection);
                      setSelectedObligationId("");
                      setPostAmount("");
                      setPostValidationError(null);
                    }}
                    className={INPUT_CLASS}
                  >
                    <option value="RECEIPT">Recebimento (Conta a receber)</option>
                    <option value="DISBURSEMENT">Pagamento (Conta a pagar)</option>
                  </select>
                </label>

                <label className="block text-sm font-medium text-zinc-700">
                  {postDirection === "RECEIPT" ? "Título a receber *" : "Título a pagar *"}
                  <select
                    required
                    value={selectedObligationId}
                    onChange={(e) => handleObligationChange(e.target.value)}
                    className={INPUT_CLASS}
                  >
                    <option value="">Selecione um título em aberto...</option>
                    {postDirection === "RECEIPT"
                      ? openReceivables.map((item) => (
                          <option key={item.id} value={item.id}>
                            {item.customerName} — Parcela {item.installmentNumber}/
                            {item.installmentCount} (Saldo: {formatMoney(item.outstandingAmount)})
                          </option>
                        ))
                      : openPayables.map((item) => (
                          <option key={item.id} value={item.id}>
                            {item.supplierName ?? "Sem fornecedor"} — {item.expenseDescription}{" "}
                            (Saldo: {formatMoney(item.outstandingAmount)})
                          </option>
                        ))}
                  </select>
                </label>

                <div className="grid gap-4 sm:grid-cols-2">
                  <label className="block text-sm font-medium text-zinc-700">
                    Valor (R$) *
                    <input
                      type="number"
                      step="0.01"
                      min="0.01"
                      required
                      value={postAmount}
                      onChange={(e) => setPostAmount(e.target.value)}
                      className={INPUT_CLASS}
                    />
                  </label>
                  <label className="block text-sm font-medium text-zinc-700">
                    Data do pagamento *
                    <input
                      type="date"
                      required
                      value={postDate}
                      onChange={(e) => setPostDate(e.target.value)}
                      className={INPUT_CLASS}
                    />
                  </label>
                </div>

                <div className="grid gap-4 sm:grid-cols-2">
                  <label className="block text-sm font-medium text-zinc-700">
                    Método *
                    <select
                      value={postMethod}
                      onChange={(e) => setPostMethod(e.target.value as PaymentMethod)}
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
                  </label>
                  <label className="block text-sm font-medium text-zinc-700">
                    Conta de caixa
                    <select
                      value={postCashAccountId}
                      onChange={(e) => setPostCashAccountId(e.target.value)}
                      className={INPUT_CLASS}
                    >
                      <option value="">Sem conta vinculada</option>
                      {cashAccounts
                        .filter((account) => account.active)
                        .map((account) => (
                          <option key={account.id} value={account.id}>
                            {account.name}
                          </option>
                        ))}
                    </select>
                  </label>
                </div>

                <label className="block text-sm font-medium text-zinc-700">
                  Referência / Comprovante
                  <input
                    type="text"
                    maxLength={255}
                    value={postReference}
                    onChange={(e) => setPostReference(e.target.value)}
                    placeholder="Ex.: PIX-2026-001"
                    className={INPUT_CLASS}
                  />
                </label>

                {postValidationError && (
                  <p role="alert" className="text-sm text-red-700">
                    {postValidationError}
                  </p>
                )}

                <div className="flex justify-end gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setIsPostOpen(false)}
                    className="rounded-md border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={isPosting}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                  >
                    {isPosting ? "Registrando..." : "Salvar pagamento"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        {/* Payment Detail Modal */}
        {selectedPayment && (
          <div className="fixed inset-0 z-40 flex items-center justify-center bg-zinc-950/50 p-4">
            <div
              role="dialog"
              aria-modal="true"
              aria-labelledby="payment-detail-title"
              className="max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-xl border border-zinc-200 bg-white p-6 shadow-xl"
            >
              <div className="flex items-center justify-between border-b border-zinc-200 pb-3">
                <h2 id="payment-detail-title" className="text-lg font-semibold text-zinc-950">
                  Detalhes do pagamento
                </h2>
                <button
                  type="button"
                  onClick={() => setSelectedPayment(null)}
                  className="rounded-md px-2 py-1 text-sm text-zinc-500 hover:bg-zinc-100"
                >
                  Fechar
                </button>
              </div>

              <dl className="mt-4 grid gap-3 text-sm sm:grid-cols-2">
                <div>
                  <dt className="text-xs text-zinc-500">Tipo</dt>
                  <dd className="font-medium text-zinc-900">
                    {directionLabel(selectedPayment.direction)}
                    {selectedPayment.refund ? " (Reembolso)" : ""}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-zinc-500">Valor</dt>
                  <dd className="font-semibold text-zinc-900">
                    {formatMoney(selectedPayment.amount)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-zinc-500">Data</dt>
                  <dd className="text-zinc-800">{formatDate(selectedPayment.paymentDate)}</dd>
                </div>
                <div>
                  <dt className="text-xs text-zinc-500">Status</dt>
                  <dd className="text-zinc-800">{paymentStatusLabel(selectedPayment.status)}</dd>
                </div>
                <div>
                  <dt className="text-xs text-zinc-500">Método</dt>
                  <dd className="text-zinc-800">{paymentMethodLabel(selectedPayment.method)}</dd>
                </div>
                <div>
                  <dt className="text-xs text-zinc-500">Conta de caixa</dt>
                  <dd className="text-zinc-800">{selectedPayment.cashAccountName ?? "—"}</dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-xs text-zinc-500">Referência</dt>
                  <dd className="text-zinc-800">{selectedPayment.reference ?? "—"}</dd>
                </div>
              </dl>

              {selectedPayment.reversalReason && (
                <div className="mt-4 rounded-lg border border-zinc-200 bg-zinc-50 p-3 text-xs text-zinc-700">
                  <strong>Motivo do estorno:</strong> {selectedPayment.reversalReason}
                </div>
              )}

              {selectedPayment.status === "POSTED" && !selectedPayment.refund && (
                <div className="mt-6 space-y-4 border-t border-zinc-200 pt-4">
                  <div className="rounded-lg border border-red-200 bg-red-50/50 p-4">
                    <h3 className="text-sm font-semibold text-red-900">Estornar pagamento</h3>
                    <p className="mt-1 text-xs text-red-700">
                      O estorno é irreversível e restaura o saldo em aberto dos títulos alocados.
                    </p>
                    <label className="mt-3 block text-xs font-medium text-red-900">
                      Motivo do estorno *
                      <input
                        type="text"
                        value={reverseReason}
                        onChange={(e) => setReverseReason(e.target.value)}
                        placeholder="Ex.: Lançamento em duplicidade"
                        className={INPUT_CLASS}
                      />
                    </label>
                    <button
                      type="button"
                      disabled={!reverseReason.trim()}
                      onClick={() => setConfirmReverseOpen(true)}
                      className="mt-3 rounded-md bg-red-700 px-3 py-1.5 text-xs font-medium text-white hover:bg-red-800 disabled:opacity-50"
                    >
                      Estornar pagamento
                    </button>
                  </div>

                  {selectedPayment.direction === "RECEIPT" && (
                    <div className="rounded-lg border border-amber-200 bg-amber-50/50 p-4">
                      <h3 className="text-sm font-semibold text-amber-900">Registrar reembolso</h3>
                      <div className="mt-2 grid gap-3 sm:grid-cols-2">
                        <label className="text-xs font-medium text-amber-900">
                          Valor do reembolso (R$) *
                          <input
                            type="number"
                            step="0.01"
                            min="0.01"
                            value={refundAmount}
                            onChange={(e) => setRefundAmount(e.target.value)}
                            className={INPUT_CLASS}
                          />
                        </label>
                        <label className="text-xs font-medium text-amber-900">
                          Método
                          <select
                            value={refundMethod}
                            onChange={(e) => setRefundMethod(e.target.value as PaymentMethod)}
                            className={INPUT_CLASS}
                          >
                            <option value="PIX">PIX</option>
                            <option value="BANK_TRANSFER">Transferência bancária</option>
                            <option value="CASH">Dinheiro</option>
                            <option value="OTHER">Outro</option>
                          </select>
                        </label>
                      </div>
                      <label className="mt-3 block text-xs font-medium text-amber-900">
                        Motivo do reembolso *
                        <input
                          type="text"
                          value={refundReason}
                          onChange={(e) => setRefundReason(e.target.value)}
                          placeholder="Ex.: Devolução parcial acordada"
                          className={INPUT_CLASS}
                        />
                      </label>
                      <button
                        type="button"
                        disabled={!refundReason.trim() || !refundAmount.trim()}
                        onClick={() => setConfirmRefundOpen(true)}
                        className="mt-3 rounded-md bg-amber-700 px-3 py-1.5 text-xs font-medium text-white hover:bg-amber-800 disabled:opacity-50"
                      >
                        Registrar reembolso
                      </button>
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        )}

        {/* Cash Account Form Modal */}
        {isAccountFormOpen && (
          <div className="fixed inset-0 z-40 flex items-center justify-center bg-zinc-950/50 p-4">
            <div
              role="dialog"
              aria-modal="true"
              aria-labelledby="cash-account-modal-title"
              className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-xl border border-zinc-200 bg-white p-6 shadow-xl"
            >
              <div className="flex items-center justify-between border-b border-zinc-200 pb-3">
                <h2 id="cash-account-modal-title" className="text-lg font-semibold text-zinc-950">
                  {editingAccount ? "Editar conta de caixa" : "Nova conta de caixa"}
                </h2>
                <button
                  type="button"
                  onClick={() => setIsAccountFormOpen(false)}
                  className="rounded-md px-2 py-1 text-sm text-zinc-500 hover:bg-zinc-100"
                >
                  Fechar
                </button>
              </div>

              <form onSubmit={handleSaveAccount} className="mt-4 space-y-4">
                <label className="block text-sm font-medium text-zinc-700">
                  Nome da conta *
                  <input
                    type="text"
                    required
                    maxLength={120}
                    value={accountForm.name}
                    onChange={(e) => setAccountForm({ ...accountForm, name: e.target.value })}
                    placeholder="Ex.: Conta Corrente Principal"
                    className={INPUT_CLASS}
                  />
                </label>

                <div className="grid gap-4 sm:grid-cols-2">
                  <label className="block text-sm font-medium text-zinc-700">
                    Tipo de canal *
                    <select
                      value={accountForm.channelType}
                      onChange={(e) =>
                        setAccountForm({
                          ...accountForm,
                          channelType: e.target.value as CashAccountType,
                        })
                      }
                      className={INPUT_CLASS}
                    >
                      <option value="BANK_ACCOUNT">Conta bancária</option>
                      <option value="PIX_ACCOUNT">Conta PIX</option>
                      <option value="CASH_BOX">Caixa físico</option>
                      <option value="CARD_CLEARING">Adquirente / Cartão</option>
                      <option value="OTHER">Outro</option>
                    </select>
                  </label>
                  <label className="block text-sm font-medium text-zinc-700">
                    Saldo de abertura (R$)
                    <input
                      type="number"
                      step="0.01"
                      value={accountForm.openingBalance ?? "0.00"}
                      onChange={(e) =>
                        setAccountForm({ ...accountForm, openingBalance: e.target.value })
                      }
                      className={INPUT_CLASS}
                    />
                  </label>
                </div>

                <div className="grid gap-4 sm:grid-cols-2">
                  <label className="block text-sm font-medium text-zinc-700">
                    Banco
                    <input
                      type="text"
                      value={accountForm.bankName ?? ""}
                      onChange={(e) => setAccountForm({ ...accountForm, bankName: e.target.value })}
                      className={INPUT_CLASS}
                    />
                  </label>
                  <label className="block text-sm font-medium text-zinc-700">
                    Chave PIX
                    <input
                      type="text"
                      value={accountForm.pixKey ?? ""}
                      onChange={(e) => setAccountForm({ ...accountForm, pixKey: e.target.value })}
                      className={INPUT_CLASS}
                    />
                  </label>
                </div>

                <div className="flex justify-end gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setIsAccountFormOpen(false)}
                    className="rounded-md border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={isSavingAccount}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                  >
                    {isSavingAccount ? "Salvando..." : "Salvar conta"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        <ConfirmDialog
          open={confirmReverseOpen}
          title="Confirmar estorno de pagamento"
          description={`Esta ação é irreversível. O pagamento de ${formatMoney(selectedPayment?.amount)} será marcado como estornado e o saldo em aberto será restaurado. Motivo: "${reverseReason.trim()}".`}
          confirmLabel="Confirmar estorno"
          tone="danger"
          isLoading={isReversing}
          onConfirm={handleConfirmReverse}
          onCancel={() => setConfirmReverseOpen(false)}
        />

        <ConfirmDialog
          open={confirmRefundOpen}
          title="Confirmar reembolso"
          description={`Deseja registrar um reembolso de ${formatMoney(refundAmount)} para este recebimento? Motivo: "${refundReason.trim()}".`}
          confirmLabel="Confirmar reembolso"
          tone="warning"
          isLoading={isRefunding}
          onConfirm={handleConfirmRefund}
          onCancel={() => setConfirmRefundOpen(false)}
        />

        <ConfirmDialog
          open={Boolean(accountToDeactivate)}
          title="Desativar conta de caixa"
          description={`Deseja desativar a conta "${accountToDeactivate?.name ?? ""}"? Ela não poderá ser usada em novos lançamentos, mas o histórico será preservado.`}
          confirmLabel="Desativar conta"
          tone="danger"
          isLoading={isDeactivatingAccount}
          onConfirm={handleConfirmDeactivateAccount}
          onCancel={() => setAccountToDeactivate(null)}
        />
      </main>
    </ProtectedRoute>
  );
}
