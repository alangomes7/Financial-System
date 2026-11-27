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
import { fetchSuppliers, Supplier } from "@/lib/suppliers";
import {
  cancelExpense,
  createExpense,
  createExpenseCategory,
  deleteExpenseAttachment,
  downloadExpenseAttachment,
  Expense,
  ExpenseAttachment,
  ExpenseCategory,
  ExpenseStatus,
  fetchExpenseById,
  fetchExpenseCategories,
  fetchExpenses,
  PayableStatus,
  RecurrenceInterval,
  uploadExpenseAttachment,
} from "@/lib/expenses";

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

function formatMoney(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === "") return "R$ 0,00";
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

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function intervalLabel(interval: RecurrenceInterval | null): string {
  switch (interval) {
    case "WEEKLY":
      return "Semanal";
    case "BIWEEKLY":
      return "Quinzenal";
    case "MONTHLY":
      return "Mensal";
    case "QUARTERLY":
      return "Trimestral";
    case "YEARLY":
      return "Anual";
    default:
      return "—";
  }
}

function expenseStatusLabel(status: ExpenseStatus): string {
  return status === "CANCELLED" ? "Cancelada" : "Lançada";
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

export default function ExpensesPage() {
  const { token, user } = useAuth();
  const canManage = Boolean(
    user?.roles.some((role) => role === "ADMINISTRATOR" || role === "SUPERUSER"),
  );

  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [categories, setCategories] = useState<ExpenseCategory[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | ExpenseStatus>("ALL");
  const [recurringFilter, setRecurringFilter] = useState<"ALL" | "YES" | "NO">("ALL");
  const [sort, setSort] = useState("issueDate,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  // Create form state
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [categoryId, setCategoryId] = useState("");
  const [supplierId, setSupplierId] = useState("");
  const [description, setDescription] = useState("");
  const [amount, setAmount] = useState("");
  const [issueDate, setIssueDate] = useState("");
  const [dueDate, setDueDate] = useState("");
  const [recurring, setRecurring] = useState(false);
  const [recurrenceInterval, setRecurrenceInterval] = useState<RecurrenceInterval>("MONTHLY");
  const [recurrenceOccurrences, setRecurrenceOccurrences] = useState("3");
  const [notes, setNotes] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Quick category creation
  const [showNewCategory, setShowNewCategory] = useState(false);
  const [newCategoryName, setNewCategoryName] = useState("");
  const [isCreatingCategory, setIsCreatingCategory] = useState(false);

  // Selected expense detail state
  const [selectedExpense, setSelectedExpense] = useState<Expense | null>(null);
  const [cancelReason, setCancelReason] = useState("");
  const [isCancelling, setIsCancelling] = useState(false);
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [attachmentToDelete, setAttachmentToDelete] = useState<ExpenseAttachment | null>(null);
  const [isDeletingAttachment, setIsDeletingAttachment] = useState(false);
  const [isUploading, setIsUploading] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    Promise.all([
      fetchExpenseCategories(token, true),
      fetchSuppliers(token, { active: true, size: 100, sort: "legalName,asc" }),
    ])
      .then(([catList, supPage]) => {
        if (cancelled) return;
        setCategories(catList);
        setSuppliers(supPage.content);
        if (catList.length > 0) {
          setCategoryId((prev) => prev || catList[0].id);
        }
        if (supPage.content.length > 0) {
          setSupplierId((prev) => prev || supPage.content[0].id);
        }
      })
      .catch(() => {
        // Handled by main load / form validation
      });

    return () => {
      cancelled = true;
    };
  }, [token, canManage]);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchExpenses(token, {
      search,
      categoryId: categoryFilter || undefined,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      recurring:
        recurringFilter === "ALL" ? undefined : recurringFilter === "YES",
      page,
      size: 20,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setExpenses(result.content);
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
  }, [token, canManage, search, categoryFilter, statusFilter, recurringFilter, page, sort, refreshTick]);

  const handleCreateCategory = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !newCategoryName.trim()) return;
    setIsCreatingCategory(true);
    try {
      const created = await createExpenseCategory(token, {
        name: newCategoryName.trim(),
      });
      setCategories((prev) => [...prev, created].sort((a, b) => a.name.localeCompare(b.name)));
      setCategoryId(created.id);
      setNewCategoryName("");
      setShowNewCategory(false);
      toast.success("Categoria criada com sucesso.");
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsCreatingCategory(false);
    }
  };

  const handleCreateExpense = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token) return;
    if (!categoryId || !supplierId) {
      toast.error("Selecione a categoria e o fornecedor.");
      return;
    }

    setIsSubmitting(true);
    try {
      const created = await createExpense(token, {
        categoryId,
        supplierId,
        description: description.trim(),
        amount,
        issueDate,
        dueDate,
        recurring,
        recurrenceInterval: recurring ? recurrenceInterval : null,
        recurrenceOccurrences: recurring ? Number(recurrenceOccurrences) : null,
        notes: notes.trim() || null,
      });
      toast.success("Despesa registrada e conta(s) a pagar gerada(s).");
      setDescription("");
      setAmount("");
      setNotes("");
      setRecurring(false);
      setShowCreateForm(false);
      setSelectedExpense(created);
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleSelectExpense = async (id: string) => {
    if (!token) return;
    try {
      const detail = await fetchExpenseById(token, id);
      setSelectedExpense(detail);
      setCancelReason("");
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  const handleRequestCancelExpense = (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedExpense || !cancelReason.trim()) return;
    setConfirmCancelOpen(true);
  };

  const handleCancelExpense = async () => {
    if (!token || !selectedExpense || !cancelReason.trim()) return;
    setIsCancelling(true);
    try {
      const updated = await cancelExpense(token, selectedExpense.id, cancelReason.trim());
      setSelectedExpense(updated);
      setCancelReason("");
      setConfirmCancelOpen(false);
      toast.success("Despesa cancelada com preservação do histórico.");
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsCancelling(false);
    }
  };

  const handleUploadAttachment = async (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!token || !selectedExpense || !file) return;

    setIsUploading(true);
    try {
      await uploadExpenseAttachment(token, selectedExpense.id, file);
      const updated = await fetchExpenseById(token, selectedExpense.id);
      setSelectedExpense(updated);
      toast.success("Anexo enviado com sucesso.");
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsUploading(false);
    }
  };

  const handleDownloadAttachment = async (attachment: ExpenseAttachment) => {
    if (!token || !selectedExpense) return;
    try {
      const blob = await downloadExpenseAttachment(token, selectedExpense.id, attachment.id);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = attachment.originalFilename;
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      URL.revokeObjectURL(url);
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    }
  };

  const handleConfirmDeleteAttachment = async () => {
    if (!token || !selectedExpense || !attachmentToDelete) return;
    setIsDeletingAttachment(true);
    try {
      await deleteExpenseAttachment(token, selectedExpense.id, attachmentToDelete.id);
      const updated = await fetchExpenseById(token, selectedExpense.id);
      setSelectedExpense(updated);
      setAttachmentToDelete(null);
      toast.success("Anexo removido.");
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsDeletingAttachment(false);
    }
  };

  const parsedAmount = Number(amount);
  const parsedOccurrences = Number(recurrenceOccurrences);
  const previewTotal =
    !Number.isNaN(parsedAmount) && parsedAmount > 0
      ? recurring && !Number.isNaN(parsedOccurrences) && parsedOccurrences >= 2
        ? parsedAmount * parsedOccurrences
        : parsedAmount
      : 0;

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
              <span>Despesas</span>
            </div>
            <h1 className="mt-1 text-2xl font-semibold tracking-tight text-zinc-900">
              Despesas
            </h1>
          </div>
          <div className="flex items-center gap-3">
            <Link
              href="/payables"
              className="rounded-md border border-zinc-300 px-3.5 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-100"
            >
              Contas a pagar
            </Link>
            {canManage && (
              <button
                type="button"
                onClick={() => {
                  if (!showCreateForm) {
                    const today = getBusinessToday();
                    setIssueDate(today);
                    setDueDate(today);
                  }
                  setShowCreateForm((visible) => !visible);
                }}
                className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800"
              >
                {showCreateForm ? "Fechar formulário" : "Nova despesa"}
              </button>
            )}
            <UserNav />
          </div>
        </header>

        {!canManage ? (
          <section className="rounded-lg border border-amber-200 bg-amber-50 p-6 text-sm text-amber-900">
            Você não possui permissão para gerenciar despesas.
          </section>
        ) : (
          <>
            {showCreateForm && (
              <section className="rounded-lg border border-zinc-200 bg-white p-6 shadow-sm">
                <h2 className="text-lg font-semibold text-zinc-900">Registrar despesa</h2>
                <p className="mb-4 text-sm text-zinc-600">
                  Ao registrar uma despesa, a(s) conta(s) a pagar vinculada(s) são criadas automaticamente.
                </p>

                <form onSubmit={handleCreateExpense} className="grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div>
                    <div className="flex items-center justify-between">
                      <label
                        htmlFor="expense-category"
                        className="text-sm font-medium text-zinc-700"
                      >
                        Categoria *
                      </label>
                      <button
                        type="button"
                        onClick={() => setShowNewCategory((v) => !v)}
                        className="text-xs font-medium text-zinc-600 underline hover:text-zinc-900"
                      >
                        {showNewCategory ? "Cancelar" : "+ Nova categoria"}
                      </button>
                    </div>
                    <select
                      id="expense-category"
                      required
                      value={categoryId}
                      onChange={(e) => setCategoryId(e.target.value)}
                      className={INPUT_CLASS}
                    >
                      <option value="">Selecione...</option>
                      {categories.map((cat) => (
                        <option key={cat.id} value={cat.id}>
                          {cat.name}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label
                      htmlFor="expense-supplier"
                      className="text-sm font-medium text-zinc-700"
                    >
                      Fornecedor *
                    </label>
                    <select
                      id="expense-supplier"
                      required
                      value={supplierId}
                      onChange={(e) => setSupplierId(e.target.value)}
                      className={INPUT_CLASS}
                    >
                      <option value="">Selecione...</option>
                      {suppliers.map((sup) => (
                        <option key={sup.id} value={sup.id}>
                          {sup.tradeName || sup.legalName}
                        </option>
                      ))}
                    </select>
                  </div>

                  {showNewCategory && (
                    <div className="md:col-span-2 flex items-end gap-2 rounded-md border border-zinc-200 bg-zinc-50 p-3">
                      <div className="flex-1">
                        <label className="text-xs font-medium text-zinc-700">
                          Nome da nova categoria
                        </label>
                        <input
                          type="text"
                          value={newCategoryName}
                          onChange={(e) => setNewCategoryName(e.target.value)}
                          placeholder="Ex.: Logística e Frete"
                          className={INPUT_CLASS}
                        />
                      </div>
                      <button
                        type="button"
                        disabled={isCreatingCategory || !newCategoryName.trim()}
                        onClick={handleCreateCategory}
                        className="rounded-md bg-zinc-900 px-3 py-2 text-xs font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                      >
                        {isCreatingCategory ? "Salvando..." : "Adicionar"}
                      </button>
                    </div>
                  )}

                  <div className="md:col-span-2">
                    <label
                      htmlFor="expense-description"
                      className="text-sm font-medium text-zinc-700"
                    >
                      Descrição *
                    </label>
                    <input
                      id="expense-description"
                      type="text"
                      required
                      maxLength={500}
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      placeholder="Ex.: Aluguel comercial — competência novembro"
                      className={INPUT_CLASS}
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="expense-amount"
                      className="text-sm font-medium text-zinc-700"
                    >
                      {recurring ? "Valor por ocorrência (R$) *" : "Valor (R$) *"}
                    </label>
                    <input
                      id="expense-amount"
                      type="number"
                      step="0.01"
                      min="0.01"
                      required
                      value={amount}
                      onChange={(e) => setAmount(e.target.value)}
                      placeholder="0.00"
                      className={INPUT_CLASS}
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label
                        htmlFor="expense-issue-date"
                        className="text-sm font-medium text-zinc-700"
                      >
                        Data de emissão *
                      </label>
                      <input
                        id="expense-issue-date"
                        type="date"
                        required
                        value={issueDate}
                        onChange={(e) => setIssueDate(e.target.value)}
                        className={INPUT_CLASS}
                      />
                    </div>
                    <div>
                      <label
                        htmlFor="expense-due-date"
                        className="text-sm font-medium text-zinc-700"
                      >
                        {recurring ? "1º vencimento *" : "Data de vencimento *"}
                      </label>
                      <input
                        id="expense-due-date"
                        type="date"
                        required
                        value={dueDate}
                        onChange={(e) => setDueDate(e.target.value)}
                        className={INPUT_CLASS}
                      />
                    </div>
                  </div>

                  <div className="md:col-span-2 rounded-md border border-zinc-200 bg-zinc-50 p-4">
                    <label className="flex items-center gap-2 text-sm font-medium text-zinc-800">
                      <input
                        type="checkbox"
                        checked={recurring}
                        onChange={(e) => setRecurring(e.target.checked)}
                        className="h-4 w-4 rounded border-zinc-300"
                      />
                      Despesa recorrente
                    </label>
                    {recurring && (
                      <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2">
                        <div>
                          <label
                            htmlFor="expense-recurrence-interval"
                            className="text-xs font-medium text-zinc-700"
                          >
                            Periodicidade *
                          </label>
                          <select
                            id="expense-recurrence-interval"
                            value={recurrenceInterval}
                            onChange={(e) =>
                              setRecurrenceInterval(e.target.value as RecurrenceInterval)
                            }
                            className={INPUT_CLASS}
                          >
                            <option value="WEEKLY">Semanal</option>
                            <option value="BIWEEKLY">Quinzenal</option>
                            <option value="MONTHLY">Mensal</option>
                            <option value="QUARTERLY">Trimestral</option>
                            <option value="YEARLY">Anual</option>
                          </select>
                        </div>
                        <div>
                          <label
                            htmlFor="expense-recurrence-occurrences"
                            className="text-xs font-medium text-zinc-700"
                          >
                            Quantidade de ocorrências (2 a 60) *
                          </label>
                          <input
                            id="expense-recurrence-occurrences"
                            type="number"
                            min={2}
                            max={60}
                            required
                            value={recurrenceOccurrences}
                            onChange={(e) => setRecurrenceOccurrences(e.target.value)}
                            className={INPUT_CLASS}
                          />
                        </div>
                      </div>
                    )}
                    <p className="mt-2 text-xs text-zinc-600">
                      Total previsto: <strong className="text-zinc-900">{formatMoney(previewTotal)}</strong>
                    </p>
                  </div>

                  <div className="md:col-span-2">
                    <label
                      htmlFor="expense-notes"
                      className="text-sm font-medium text-zinc-700"
                    >
                      Observações
                    </label>
                    <textarea
                      id="expense-notes"
                      rows={2}
                      maxLength={1000}
                      value={notes}
                      onChange={(e) => setNotes(e.target.value)}
                      className={INPUT_CLASS}
                    />
                  </div>

                  <div className="md:col-span-2 flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setShowCreateForm(false)}
                      className="rounded-md border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-100"
                    >
                      Cancelar
                    </button>
                    <button
                      type="submit"
                      disabled={isSubmitting}
                      className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                    >
                      {isSubmitting ? "Salvando..." : "Salvar despesa"}
                    </button>
                  </div>
                </form>
              </section>
            )}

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
                  value={categoryFilter}
                  onChange={(e) => {
                    setCategoryFilter(e.target.value);
                    setPage(0);
                  }}
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                >
                  <option value="">Todas as categorias</option>
                  {categories.map((cat) => (
                    <option key={cat.id} value={cat.id}>
                      {cat.name}
                    </option>
                  ))}
                </select>
                <select
                  value={statusFilter}
                  onChange={(e) => {
                    setStatusFilter(e.target.value as "ALL" | ExpenseStatus);
                    setPage(0);
                  }}
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                >
                  <option value="ALL">Todos os status</option>
                  <option value="POSTED">Lançada</option>
                  <option value="CANCELLED">Cancelada</option>
                </select>
                <select
                  value={recurringFilter}
                  onChange={(e) => {
                    setRecurringFilter(e.target.value as "ALL" | "YES" | "NO");
                    setPage(0);
                  }}
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm"
                >
                  <option value="ALL">Recorrência: Todas</option>
                  <option value="YES">Apenas recorrentes</option>
                  <option value="NO">Apenas avulsas</option>
                </select>
              </div>
              <div className="mt-3 flex items-center justify-between text-xs text-zinc-500">
                <span>{totalElements} despesa(s) encontrada(s)</span>
                <select
                  value={sort}
                  onChange={(e) => setSort(e.target.value)}
                  className="rounded-md border border-zinc-300 px-2 py-1 text-xs text-zinc-700"
                >
                  <option value="issueDate,desc">Emissão (mais recente)</option>
                  <option value="dueDate,asc">Vencimento (mais próximo)</option>
                  <option value="totalAmount,desc">Maior valor</option>
                </select>
              </div>

              {loadError && (
                <div className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
                  {loadError}
                </div>
              )}

              {isLoading ? (
                <p className="py-10 text-center text-sm text-zinc-500">Carregando despesas...</p>
              ) : expenses.length === 0 ? (
                <p className="py-10 text-center text-sm text-zinc-500">
                  Nenhuma despesa encontrada para os filtros informados.
                </p>
              ) : (
                <div className="mt-4 overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                      <tr>
                        <th className="py-2 pr-3">Descrição</th>
                        <th className="py-2 pr-3">Categoria</th>
                        <th className="py-2 pr-3">Fornecedor</th>
                        <th className="py-2 pr-3">Emissão</th>
                        <th className="py-2 pr-3">Vencimento</th>
                        <th className="py-2 pr-3 text-right">Total</th>
                        <th className="py-2 pr-3 text-right">Em aberto</th>
                        <th className="py-2 pr-3">Status</th>
                        <th className="py-2 text-right">Ações</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-zinc-100">
                      {expenses.map((expense) => (
                        <tr key={expense.id} className="hover:bg-zinc-50">
                          <td className="py-3 pr-3 font-medium text-zinc-900">
                            <div>{expense.description}</div>
                            {expense.recurring && (
                              <span className="mt-0.5 inline-block rounded bg-indigo-50 px-1.5 py-0.5 text-[11px] font-medium text-indigo-700">
                                Recorrente ({expense.recurrenceOccurrences}x ·{" "}
                                {intervalLabel(expense.recurrenceInterval)})
                              </span>
                            )}
                          </td>
                          <td className="py-3 pr-3 text-zinc-700">{expense.categoryName}</td>
                          <td className="py-3 pr-3 text-zinc-700">{expense.supplierName}</td>
                          <td className="py-3 pr-3 text-zinc-600">{formatDate(expense.issueDate)}</td>
                          <td className="py-3 pr-3 text-zinc-600">{formatDate(expense.dueDate)}</td>
                          <td className="py-3 pr-3 text-right font-medium text-zinc-900">
                            {formatMoney(expense.totalAmount)}
                          </td>
                          <td className="py-3 pr-3 text-right text-zinc-700">
                            {formatMoney(expense.outstandingAmount)}
                          </td>
                          <td className="py-3 pr-3">
                            <span
                              className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${
                                expense.status === "CANCELLED"
                                  ? "bg-zinc-100 text-zinc-600"
                                  : "bg-emerald-50 text-emerald-700"
                              }`}
                            >
                              {expenseStatusLabel(expense.status)}
                            </span>
                          </td>
                          <td className="py-3 text-right">
                            <button
                              type="button"
                              onClick={() => handleSelectExpense(expense.id)}
                              className="rounded-md border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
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

            {selectedExpense && (
              <section className="rounded-lg border border-zinc-300 bg-white p-6 shadow-sm">
                <div className="flex flex-wrap items-start justify-between gap-4 border-b border-zinc-200 pb-4">
                  <div>
                    <h2 className="text-lg font-semibold text-zinc-900">
                      {selectedExpense.description}
                    </h2>
                    <p className="text-sm text-zinc-600">
                      {selectedExpense.categoryName} · {selectedExpense.supplierName}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => setSelectedExpense(null)}
                    className="rounded-md border border-zinc-300 px-3 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                  >
                    Fechar
                  </button>
                </div>

                <div className="mt-4 grid grid-cols-2 gap-4 text-sm md:grid-cols-4">
                  <div>
                    <p className="text-xs text-zinc-500">Valor total</p>
                    <p className="font-semibold text-zinc-900">
                      {formatMoney(selectedExpense.totalAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Valor pago</p>
                    <p className="font-semibold text-emerald-700">
                      {formatMoney(selectedExpense.allocatedAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Saldo em aberto</p>
                    <p className="font-semibold text-amber-800">
                      {formatMoney(selectedExpense.outstandingAmount)}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-zinc-500">Emissão / 1º vencimento</p>
                    <p className="font-medium text-zinc-900">
                      {formatDate(selectedExpense.issueDate)} · {formatDate(selectedExpense.dueDate)}
                    </p>
                  </div>
                </div>

                {selectedExpense.notes && (
                  <p className="mt-3 rounded bg-zinc-50 p-3 text-xs text-zinc-700">
                    <strong>Observações:</strong> {selectedExpense.notes}
                  </p>
                )}

                {selectedExpense.status === "CANCELLED" && (
                  <p className="mt-3 rounded bg-red-50 p-3 text-xs text-red-800">
                    <strong>Despesa cancelada:</strong> {selectedExpense.cancellationReason}
                  </p>
                )}

                {/* Linked Payables */}
                <div className="mt-6">
                  <div className="flex items-center justify-between">
                    <h3 className="text-sm font-semibold text-zinc-900">
                      Contas a pagar vinculadas ({selectedExpense.payables.length})
                    </h3>
                    <Link
                      href="/payables"
                      className="text-xs font-medium text-zinc-700 underline hover:text-zinc-900"
                    >
                      Gerenciar pagamentos em Contas a pagar →
                    </Link>
                  </div>
                  <div className="mt-2 overflow-x-auto">
                    <table className="w-full text-left text-xs">
                      <thead className="border-b border-zinc-200 text-zinc-500">
                        <tr>
                          <th className="py-2 pr-3">Parcela</th>
                          <th className="py-2 pr-3">Vencimento</th>
                          <th className="py-2 pr-3 text-right">Original</th>
                          <th className="py-2 pr-3 text-right">Pago</th>
                          <th className="py-2 pr-3 text-right">Saldo</th>
                          <th className="py-2">Status</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-zinc-100">
                        {selectedExpense.payables.map((payable) => (
                          <tr key={payable.id}>
                            <td className="py-2 pr-3">
                              {payable.installmentNumber}/{payable.installmentCount}
                            </td>
                            <td className="py-2 pr-3">{formatDate(payable.dueDate)}</td>
                            <td className="py-2 pr-3 text-right">
                              {formatMoney(payable.originalAmount)}
                            </td>
                            <td className="py-2 pr-3 text-right">
                              {formatMoney(payable.allocatedAmount)}
                            </td>
                            <td className="py-2 pr-3 text-right font-medium">
                              {formatMoney(payable.outstandingAmount)}
                            </td>
                            <td className="py-2">
                              <span
                                className={`inline-block rounded-full px-2 py-0.5 text-[11px] font-medium ${payableStatusBadgeClass(payable.status)}`}
                              >
                                {payableStatusLabel(payable.status)}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>

                {/* Attachments */}
                <div className="mt-6 border-t border-zinc-200 pt-5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-semibold text-zinc-900">
                        Anexos ({selectedExpense.attachments.length})
                      </h3>
                      <p className="text-xs text-zinc-500">
                        Tipos aceitos: PDF, PNG, JPG, WEBP, CSV, XLSX (máx. 5 MB). Acesso restrito a usuários autenticados.
                      </p>
                    </div>
                    {selectedExpense.status !== "CANCELLED" && (
                      <label className="cursor-pointer rounded-md border border-zinc-300 bg-white px-3 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-100">
                        {isUploading ? "Enviando..." : "Enviar anexo"}
                        <input
                          type="file"
                          disabled={isUploading}
                          accept=".pdf,.png,.jpg,.jpeg,.webp,.csv,.xlsx"
                          onChange={handleUploadAttachment}
                          className="hidden"
                        />
                      </label>
                    )}
                  </div>

                  {selectedExpense.attachments.length === 0 ? (
                    <p className="mt-3 text-xs text-zinc-500">Nenhum anexo vinculado.</p>
                  ) : (
                    <ul className="mt-3 divide-y divide-zinc-100 rounded-md border border-zinc-200">
                      {selectedExpense.attachments.map((att) => (
                        <li
                          key={att.id}
                          className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 text-xs"
                        >
                          <div>
                            <p className="font-medium text-zinc-900">{att.originalFilename}</p>
                            <p className="text-zinc-500">
                              {att.contentType} · {formatFileSize(att.fileSize)}
                            </p>
                          </div>
                          <div className="flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => handleDownloadAttachment(att)}
                              className="rounded border border-zinc-300 px-2.5 py-1 font-medium text-zinc-700 hover:bg-zinc-100"
                            >
                              Baixar
                            </button>
                            {selectedExpense.status !== "CANCELLED" && (
                              <button
                                type="button"
                                onClick={() => setAttachmentToDelete(att)}
                                className="rounded border border-red-200 px-2.5 py-1 font-medium text-red-700 hover:bg-red-50"
                              >
                                Remover
                              </button>
                            )}
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>

                {/* Cancel Expense */}
                {selectedExpense.status === "POSTED" &&
                  Number(selectedExpense.allocatedAmount) === 0 && (
                    <form
                      onSubmit={handleRequestCancelExpense}
                      className="mt-6 border-t border-zinc-200 pt-5"
                    >
                      <h3 className="text-sm font-semibold text-red-800">Cancelar despesa</h3>
                      <p className="text-xs text-zinc-600">
                        O registro histórico permanece preservado e as contas a pagar em aberto serão canceladas.
                      </p>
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
          title="Cancelar despesa"
          description={`Esta ação é irreversível. A despesa "${selectedExpense?.description ?? ""}" e suas contas a pagar em aberto serão canceladas. Motivo: "${cancelReason.trim()}".`}
          confirmLabel="Confirmar cancelamento"
          tone="danger"
          isLoading={isCancelling}
          onConfirm={handleCancelExpense}
          onCancel={() => setConfirmCancelOpen(false)}
        />

        <ConfirmDialog
          open={Boolean(attachmentToDelete)}
          title="Remover anexo"
          description={`Deseja remover permanentemente o anexo "${attachmentToDelete?.originalFilename ?? ""}"?`}
          confirmLabel="Remover anexo"
          tone="danger"
          isLoading={isDeletingAttachment}
          onConfirm={handleConfirmDeleteAttachment}
          onCancel={() => setAttachmentToDelete(null)}
        />
      </main>
    </ProtectedRoute>
  );
}
