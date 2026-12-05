"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { WhatsAppMessageDialog } from "@/components/whatsapp/WhatsAppMessageDialog";
import { WhatsAppMessageHistory } from "@/components/whatsapp/WhatsAppMessageHistory";
import { WhatsAppReminderModal } from "@/components/whatsapp-reminder-modal";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { getBusinessToday } from "@/lib/dashboard";
import { Customer, fetchCustomers } from "@/lib/customers";
import { fetchProducts, Product } from "@/lib/products";
import {
  fetchReminders,
  Reminder,
  reminderStatusBadgeClass,
  reminderStatusLabel,
} from "@/lib/reminders";
import {
  cancelSale,
  adjustSaleInstallments,
  confirmSale,
  createSale,
  fetchSaleById,
  fetchSales,
  PaymentMethod,
  recordSalePayment,
  Sale,
  SaleRequest,
  SaleStatus,
} from "@/lib/sales";

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

interface SaleItemFormLine {
  productId: string;
  quantity: string;
  unitPrice: string;
  discount: string;
}

const EMPTY_LINE: SaleItemFormLine = {
  productId: "",
  quantity: "1.0000",
  unitPrice: "",
  discount: "0.00",
};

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

function saleStatusLabel(status: SaleStatus): string {
  switch (status) {
    case "DRAFT":
      return "Rascunho";
    case "PENDING":
      return "Em aberto";
    case "PARTIALLY_PAID":
      return "Parcialmente pago";
    case "PAID":
      return "Pago";
    case "OVERDUE":
      return "Vencida";
    case "CANCELLED":
      return "Cancelada";
    case "REFUNDED":
      return "Estornada";
    default:
      return status;
  }
}

function saleStatusBadgeClass(status: SaleStatus): string {
  switch (status) {
    case "PAID":
      return "bg-emerald-50 text-emerald-700";
    case "PARTIALLY_PAID":
      return "bg-blue-50 text-blue-700";
    case "OVERDUE":
      return "bg-red-50 text-red-700";
    case "CANCELLED":
    case "REFUNDED":
      return "bg-zinc-100 text-zinc-600";
    case "DRAFT":
      return "bg-amber-50 text-amber-800";
    default:
      return "bg-zinc-100 text-zinc-800";
  }
}

export default function SalesPage() {
  const { token, account } = useAuth();
  const canManage = account?.accountType === "COMPANY";

  const [sales, setSales] = useState<Sale[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | SaleStatus>("ALL");
  const [sort, setSort] = useState("createdAt,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [customers, setCustomers] = useState<Customer[]>([]);
  const [products, setProducts] = useState<Product[]>([]);

  const [selectedSale, setSelectedSale] = useState<Sale | null>(null);
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const [customerId, setCustomerId] = useState("");
  const [saleDate, setSaleDate] = useState("");
  const [confirmImmediately, setConfirmImmediately] = useState(true);
  const [saleDiscount, setSaleDiscount] = useState("0.00");
  const [additionalCharges, setAdditionalCharges] = useState("0.00");
  const [installmentCount, setInstallmentCount] = useState("1");
  const [firstDueDate, setFirstDueDate] = useState("");
  const [installmentIntervalDays, setInstallmentIntervalDays] = useState("30");
  const [notes, setNotes] = useState("");
  const [lines, setLines] = useState<SaleItemFormLine[]>([{ ...EMPTY_LINE }]);

  const [paymentReceivableId, setPaymentReceivableId] = useState<string>("");
  const [paymentAmount, setPaymentAmount] = useState("");
  const [paymentDate, setPaymentDate] = useState("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("PIX");
  const [paymentReference, setPaymentReference] = useState("");
  const [isPaying, setIsPaying] = useState(false);
  const [isEditingInstallments, setIsEditingInstallments] = useState(false);
  const [installmentBalances, setInstallmentBalances] = useState<Record<number, string>>({});
  const [isSavingInstallments, setIsSavingInstallments] = useState(false);

  const [cancelReason, setCancelReason] = useState("");
  const [isCancelling, setIsCancelling] = useState(false);
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [confirmDraftOpen, setConfirmDraftOpen] = useState(false);
  const [isConfirming, setIsConfirming] = useState(false);

  const [reminderModalOpen, setReminderModalOpen] = useState(false);
  const [reminderReceivableId, setReminderReceivableId] = useState<string | null>(null);
  const [saleReminders, setSaleReminders] = useState<Reminder[]>([]);
  const [isLoadingSaleReminders, setIsLoadingSaleReminders] = useState(false);
  const [saleRemindersTick, setSaleRemindersTick] = useState(0);
  const [whatsAppDialogOpen, setWhatsAppDialogOpen] = useState(false);
  const [whatsAppHistoryTick, setWhatsAppHistoryTick] = useState(0);

  useEffect(() => {
    if (!token || !canManage || !selectedSale?.id) {
      return;
    }
    let cancelled = false;
    fetchReminders(token, { saleId: selectedSale.id, size: 10, sort: "createdAt,desc" })
      .then((res) => {
        if (cancelled) return;
        setSaleReminders(res.content);
        setIsLoadingSaleReminders(false);
      })
      .catch(() => {
        if (cancelled) return;
        setIsLoadingSaleReminders(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, canManage, selectedSale?.id, saleRemindersTick]);

  const openReminderModal = (receivableId?: string | null) => {
    setReminderReceivableId(receivableId || null);
    setReminderModalOpen(true);
  };

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;

    fetchSales(token, {
      search,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      page,
      size: 10,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setSales(result.content);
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
  }, [token, canManage, search, statusFilter, page, sort, refreshTick]);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;
    Promise.all([
      fetchCustomers(token, { active: true, page: 0, size: 100 }),
      fetchProducts(token, { active: true, page: 0, size: 100 }),
    ])
      .then(([customerPage, productPage]) => {
        if (cancelled) return;
        setCustomers(customerPage.content);
        setProducts(productPage.content);
      })
      .catch(() => {
        // Handled when opening form if lists are empty.
      });
    return () => {
      cancelled = true;
    };
  }, [token, canManage]);

  const openCreateModal = () => {
    const today = getBusinessToday();
    setCustomerId(customers[0]?.id ?? "");
    setSaleDate(today);
    setPaymentDate(today);
    setConfirmImmediately(true);
    setSaleDiscount("0.00");
    setAdditionalCharges("0.00");
    setInstallmentCount("1");
    setFirstDueDate(today);
    setInstallmentIntervalDays("30");
    setNotes("");
    const firstProduct = products[0];
    setLines([
      {
        productId: firstProduct?.id ?? "",
        quantity: "1.0000",
        unitPrice: firstProduct?.price ?? "",
        discount: "0.00",
      },
    ]);
    setIsCreateOpen(true);
  };

  const updateLine = (index: number, patch: Partial<SaleItemFormLine>) => {
    setLines((current) =>
      current.map((line, i) => (i === index ? { ...line, ...patch } : line)),
    );
  };

  const handleProductSelect = (index: number, productIdValue: string) => {
    const prod = products.find((p) => p.id === productIdValue);
    updateLine(index, {
      productId: productIdValue,
      unitPrice: prod?.price ?? "",
    });
  };

  const handleCreateSale = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token) return;
    if (!customerId) {
      toast.error("Selecione um cliente ativo.");
      return;
    }
    if (lines.length === 0 || lines.some((l) => !l.productId || !l.quantity.trim())) {
      toast.error("Preencha todos os itens da venda.");
      return;
    }

    const request: SaleRequest = {
      customerId,
      saleDate: saleDate || null,
      confirmImmediately,
      items: lines.map((line) => ({
        productId: line.productId,
        quantity: line.quantity.trim(),
        unitPrice: line.unitPrice.trim() || null,
        discount: line.discount.trim() || "0.00",
      })),
      saleDiscount: saleDiscount.trim() || "0.00",
      additionalCharges: additionalCharges.trim() || "0.00",
      notes: notes.trim() || null,
      installmentCount: Number(installmentCount) || 1,
      firstDueDate: firstDueDate || saleDate || null,
      installmentIntervalDays: Number(installmentIntervalDays) || 30,
    };

    setIsSubmitting(true);
    try {
      const created = await createSale(token, request);
      setSelectedSale(created);
      setIsCreateOpen(false);
      triggerReload();
      toast.success(
        created.status === "DRAFT"
          ? "Rascunho de venda registrado."
          : "Venda confirmada e títulos a receber gerados.",
      );
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleConfirmDraft = async () => {
    if (!token || !selectedSale) return;
    setIsConfirming(true);
    try {
      const updated = await confirmSale(token, selectedSale.id);
      setSelectedSale(updated);
      setConfirmDraftOpen(false);
      triggerReload();
      toast.success("Venda confirmada e contas a receber geradas.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsConfirming(false);
    }
  };

  const handleRequestCancelSale = (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedSale) return;
    if (!cancelReason.trim()) {
      toast.error("Informe o motivo do cancelamento.");
      return;
    }
    setConfirmCancelOpen(true);
  };

  const handleCancelSale = async () => {
    if (!token || !selectedSale || !cancelReason.trim()) return;
    setIsCancelling(true);
    try {
      const updated = await cancelSale(token, selectedSale.id, cancelReason.trim());
      setSelectedSale(updated);
      setCancelReason("");
      setConfirmCancelOpen(false);
      triggerReload();
      toast.success("Venda cancelada.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsCancelling(false);
    }
  };

  const handleRecordPayment = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedSale) return;
    if (!paymentAmount.trim()) {
      toast.error("Informe o valor do recebimento.");
      return;
    }
    setIsPaying(true);
    try {
      const updated = await recordSalePayment(token, selectedSale.id, {
        receivableId: paymentReceivableId || null,
        amount: paymentAmount.trim(),
        paymentDate: paymentDate || null,
        method: paymentMethod,
        reference: paymentReference.trim() || null,
      });
      setSelectedSale(updated);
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

  const beginInstallmentEdit = () => {
    if (!selectedSale) return;
    const values: Record<number, string> = {};
    if (selectedSale.receivables.length > 0) {
      selectedSale.receivables
        .filter((r) => r.status === "OPEN" || r.status === "PARTIALLY_PAID" || r.status === "OVERDUE")
        .forEach((r) => { values[r.installmentNumber] = r.outstandingAmount; });
    } else {
      selectedSale.installmentSchedule.forEach((r) => { values[r.installmentNumber] = r.amount; });
    }
    setInstallmentBalances(values);
    setIsEditingInstallments(true);
  };

  const changeInstallmentBalance = (installmentNumber: number, amount: string) => {
    if (!selectedSale) return;
    setInstallmentBalances((current) => {
      const next = { ...current, [installmentNumber]: amount };
      const installmentNumbers = Object.keys(next).map(Number).sort((a, b) => a - b);
      const finalInstallment = installmentNumbers[installmentNumbers.length - 1];
      if (finalInstallment !== undefined && finalInstallment !== installmentNumber) {
        const totalOutstanding = selectedSale.receivables.length > 0
          ? Number(selectedSale.outstandingAmount)
          : Number(selectedSale.totalAmount);
        const assignedBeforeFinal = installmentNumbers
          .filter((number) => number !== finalInstallment)
          .reduce((sum, number) => sum + (Number(next[number]) || 0), 0);
        next[finalInstallment] = Math.max(0, totalOutstanding - assignedBeforeFinal).toFixed(2);
      }
      return next;
    });
  };

  const handleSaveInstallments = async () => {
    if (!token || !selectedSale) return;
    const installments = Object.entries(installmentBalances).map(([number, amount]) => ({
      installmentNumber: Number(number),
      outstandingAmount: amount,
    }));
    setIsSavingInstallments(true);
    try {
      const updated = await adjustSaleInstallments(token, selectedSale.id, installments);
      setSelectedSale(updated);
      setIsEditingInstallments(false);
      triggerReload();
      toast.success("Parcelas atualizadas. Os pagamentos registrados foram preservados.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsSavingInstallments(false);
    }
  };

  if (!canManage) {
    return (
      <ProtectedRoute>
        <main id="main-content" className="mx-auto w-full max-w-6xl px-6 py-10">
          <p className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            Você não tem permissão para gerenciar vendas.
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
              Vendas e Faturamento
            </h1>
          </div>
          <div className="flex items-center gap-3">
            <Link
              href="/receivables"
              className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
            >
              Ver contas a receber
            </Link>
          </div>
        </header>

        <section className="rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-lg font-semibold text-zinc-900">Histórico de vendas</h2>
              <p className="text-sm text-zinc-600">
                {totalElements} {totalElements === 1 ? "venda registrada" : "vendas registradas"}
              </p>
            </div>
            <button
              type="button"
              onClick={openCreateModal}
              className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800"
            >
              Nova venda
            </button>
          </div>

          <div className="mb-4 grid gap-3 md:grid-cols-4">
            <label className="text-sm text-zinc-700 md:col-span-2">
              Buscar
              <input
                className={INPUT_CLASS}
                value={search}
                onChange={(event) => {
                  setPage(0);
                  setSearch(event.target.value);
                }}
                placeholder="Cliente, CPF ou observações"
              />
            </label>
            <label className="text-sm text-zinc-700">
              Status
              <select
                className={INPUT_CLASS}
                value={statusFilter}
                onChange={(event) => {
                  setPage(0);
                  setStatusFilter(event.target.value as "ALL" | SaleStatus);
                }}
              >
                <option value="ALL">Todos</option>
                <option value="DRAFT">Rascunho</option>
                <option value="PENDING">Em aberto</option>
                <option value="PARTIALLY_PAID">Parcialmente pago</option>
                <option value="OVERDUE">Vencida</option>
                <option value="PAID">Pago</option>
                <option value="CANCELLED">Cancelada</option>
              </select>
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
                <option value="createdAt,desc">Mais recentes</option>
                <option value="saleDate,desc">Data da venda (recente)</option>
                <option value="totalAmount,desc">Maior valor</option>
                <option value="totalAmount,asc">Menor valor</option>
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
            <p className="py-10 text-center text-sm text-zinc-500">Carregando vendas...</p>
          ) : !loadError && sales.length === 0 ? (
            <div className="rounded-md border border-dashed border-zinc-300 px-4 py-10 text-center">
              <p className="font-medium text-zinc-800">Nenhuma venda encontrada</p>
              <p className="mt-1 text-sm text-zinc-500">
                Registre uma nova venda para gerar parcelas e contas a receber.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[740px] text-left text-sm">
                <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-3 py-3">Cliente</th>
                    <th className="px-3 py-3">Data</th>
                    <th className="px-3 py-3">Parcelas</th>
                    <th className="px-3 py-3">Total (Backend)</th>
                    <th className="px-3 py-3">Saldo em aberto</th>
                    <th className="px-3 py-3">Status</th>
                    <th className="px-3 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {sales.map((sale) => (
                    <tr key={sale.id} className="hover:bg-zinc-50">
                      <td className="px-3 py-3">
                        <button
                          type="button"
                          onClick={async () => {
                            if (!token) return;
                            try {
                              setIsEditingInstallments(false);
                              setIsLoadingSaleReminders(true);
                              setSelectedSale(await fetchSaleById(token, sale.id));
                              setPaymentDate(getBusinessToday());
                            } catch (err) {
                              toast.error(extractAuthErrorMessage(err));
                            }
                          }}
                          className="text-left font-medium text-zinc-900 hover:underline"
                        >
                          {sale.customerName}
                        </button>
                        <p className="mt-0.5 text-xs text-zinc-500">CPF: {sale.customerCpf}</p>
                      </td>
                      <td className="px-3 py-3">{formatDate(sale.saleDate)}</td>
                      <td className="px-3 py-3">
                        {sale.receivables.length || sale.installmentSchedule.length}x
                      </td>
                      <td className="px-3 py-3 font-medium text-zinc-900">
                        {formatMoney(sale.totalAmount)}
                      </td>
                      <td className="px-3 py-3">{formatMoney(sale.outstandingAmount)}</td>
                      <td className="px-3 py-3">
                        <span
                          className={`rounded-full px-2.5 py-1 text-xs font-medium ${saleStatusBadgeClass(
                            sale.status,
                          )}`}
                        >
                          {saleStatusLabel(sale.status)}
                        </span>
                      </td>
                      <td className="px-3 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => {
                            setIsEditingInstallments(false);
                            setIsLoadingSaleReminders(true);
                            setSelectedSale(sale);
                            setPaymentDate(getBusinessToday());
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

        {selectedSale && (
          <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
            <div className="mb-4 flex flex-wrap items-start justify-between gap-4 border-b border-zinc-100 pb-4">
              <div>
                <p className="text-xs font-medium uppercase text-zinc-500">
                  Venda #{selectedSale.id.slice(0, 8)}
                </p>
                <h2 className="mt-1 text-xl font-semibold text-zinc-900">
                  {selectedSale.customerName} (CPF {selectedSale.customerCpf})
                </h2>
                <p className="text-sm text-zinc-600">
                  Data: {formatDate(selectedSale.saleDate)} · Status:{" "}
                  <span className="font-medium">{saleStatusLabel(selectedSale.status)}</span>
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Link
                  href={`/sales/${selectedSale.id}/documento`}
                  target="_blank"
                  className="rounded-md border border-zinc-300 px-3 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                >
                  Gerar PDF
                </Link>
                <button
                  type="button"
                  onClick={() => setWhatsAppDialogOpen(true)}
                  className="inline-flex items-center gap-1.5 rounded-md border border-emerald-600 bg-emerald-50 px-3 py-2 text-sm font-medium text-emerald-800 hover:bg-emerald-100"
                >
                  <WhatsAppIcon className="h-4 w-4 text-emerald-700" />
                  Enviar via WhatsApp
                </button>
                {selectedSale.status === "DRAFT" && (
                  <button
                    type="button"
                    disabled={isConfirming}
                    onClick={() => setConfirmDraftOpen(true)}
                    className="rounded-md bg-emerald-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
                  >
                    {isConfirming ? "Confirmando..." : "Confirmar e gerar parcelas"}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => {
                    setIsEditingInstallments(false);
                    setSaleReminders([]);
                    setSelectedSale(null);
                  }}
                  className="rounded border border-zinc-300 px-3 py-1.5 text-sm text-zinc-700"
                >
                  Fechar
                </button>
              </div>
            </div>

            <div className="grid gap-3 rounded-md bg-zinc-50 p-4 text-sm sm:grid-cols-3 lg:grid-cols-6">
              <div>
                <p className="text-xs text-zinc-500">Subtotal bruto</p>
                <p className="font-semibold text-zinc-900">
                  {formatMoney(selectedSale.subtotalAmount)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Descontos nos itens</p>
                <p className="font-semibold text-zinc-900">
                  - {formatMoney(selectedSale.itemDiscountTotal)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Desconto geral</p>
                <p className="font-semibold text-zinc-900">
                  - {formatMoney(selectedSale.saleDiscount)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Encargos adicionais</p>
                <p className="font-semibold text-zinc-900">
                  + {formatMoney(selectedSale.additionalCharges)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Total da venda</p>
                <p className="font-semibold text-zinc-900">
                  {formatMoney(selectedSale.totalAmount)}
                </p>
              </div>
              <div>
                <p className="text-xs text-zinc-500">Saldo em aberto</p>
                <p className="font-semibold text-zinc-900">
                  {formatMoney(selectedSale.outstandingAmount)}
                </p>
              </div>
            </div>

            <div className="mt-5">
              <h3 className="mb-2 text-sm font-semibold uppercase tracking-wide text-zinc-500">
                Itens da venda
              </h3>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                    <tr>
                      <th className="py-2 pr-3">Descrição</th>
                      <th className="px-3 py-2">Tipo</th>
                      <th className="px-3 py-2">Qtd.</th>
                      <th className="px-3 py-2">Unitário</th>
                      <th className="px-3 py-2">Bruto</th>
                      <th className="px-3 py-2">Desconto</th>
                      <th className="py-2 pl-3 text-right">Líquido</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-zinc-100">
                    {selectedSale.items.map((item) => (
                      <tr key={item.id}>
                        <td className="py-2 pr-3 font-medium text-zinc-900">{item.description}</td>
                        <td className="px-3 py-2">
                          {item.kind === "PRODUCT" ? "Produto" : "Serviço"}
                        </td>
                        <td className="px-3 py-2">
                          {item.quantity} {item.unit ?? ""}
                        </td>
                        <td className="px-3 py-2">{formatMoney(item.unitPrice)}</td>
                        <td className="px-3 py-2">{formatMoney(item.grossAmount)}</td>
                        <td className="px-3 py-2">{formatMoney(item.discount)}</td>
                        <td className="py-2 pl-3 text-right font-medium text-zinc-900">
                          {formatMoney(item.netAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div className="mt-6 border-t border-zinc-200 pt-5">
              <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-sm font-semibold uppercase tracking-wide text-zinc-500">
                  Parcelas e Contas a Receber
                </h3>
                {!isEditingInstallments && selectedSale.status !== "PAID" && selectedSale.status !== "CANCELLED" && selectedSale.status !== "REFUNDED" && (
                  <button type="button" onClick={beginInstallmentEdit} className="rounded border border-zinc-300 px-3 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-50">
                    Ajustar parcelas
                  </button>
                )}
              </div>
              {selectedSale.receivables.length === 0 ? (
                <div className="rounded-md border border-zinc-200 bg-zinc-50 p-3 text-sm text-zinc-600">
                  <p className="font-medium text-zinc-800">
                    Cronograma planejado ({selectedSale.installmentSchedule.length}x)
                  </p>
                  <p className="text-xs text-zinc-500">
                    Confirme o rascunho para gerar os títulos de contas a receber.
                  </p>
                  <ul className="mt-2 divide-y divide-zinc-200">
                    {selectedSale.installmentSchedule.map((sched) => (
                      <li key={sched.id} className="flex justify-between py-1.5 text-sm">
                        <span>
                          Parcela {sched.installmentNumber}/{sched.installmentCount} · Vencimento:{" "}
                          {formatDate(sched.dueDate)}
                        </span>
                        {isEditingInstallments ? (
                          <label className="text-xs text-zinc-500">Valor restante (R$){sched.installmentNumber === Math.max(...Object.keys(installmentBalances).map(Number)) ? " · ajuste final automático" : ""}
                            <input className={`${INPUT_CLASS} w-36`} type="number" min="0.01" step="0.01" value={installmentBalances[sched.installmentNumber] ?? sched.amount} readOnly={sched.installmentNumber === Math.max(...Object.keys(installmentBalances).map(Number))} onChange={(event) => changeInstallmentBalance(sched.installmentNumber, event.target.value)} />
                          </label>
                        ) : <span className="font-medium">{formatMoney(sched.amount)}</span>}
                      </li>
                    ))}
                  </ul>
                </div>
              ) : (
                <div className="space-y-2">
                  {selectedSale.receivables.map((rec) => (
                    <div
                      key={rec.id}
                      className="rounded-md border border-zinc-200 p-3 text-sm"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div>
                          <span className="font-medium text-zinc-900">
                            Parcela {rec.installmentNumber}/{rec.installmentCount}
                          </span>{" "}
                          · Vencimento: {formatDate(rec.dueDate)}
                        </div>
                        <div className="flex items-center gap-3">
                          <span>Total da parcela: {formatMoney(rec.originalAmount)}</span>
                          <span>Pago: {formatMoney(rec.allocatedAmount)}</span>
                          {isEditingInstallments && (rec.status === "OPEN" || rec.status === "PARTIALLY_PAID" || rec.status === "OVERDUE") ? (
                            <label className="text-xs text-zinc-500">Saldo novo (R$){rec.installmentNumber === Math.max(...Object.keys(installmentBalances).map(Number)) ? " · ajuste final automático" : ""}
                              <input className={`${INPUT_CLASS} w-36`} type="number" min="0.01" step="0.01" value={installmentBalances[rec.installmentNumber] ?? rec.outstandingAmount} readOnly={rec.installmentNumber === Math.max(...Object.keys(installmentBalances).map(Number))} onChange={(event) => changeInstallmentBalance(rec.installmentNumber, event.target.value)} />
                            </label>
                          ) : <span className="font-semibold text-zinc-900">Restante: {formatMoney(rec.outstandingAmount)}</span>}
                          <span className="rounded-full bg-zinc-100 px-2 py-0.5 text-xs font-medium text-zinc-800">
                            {rec.status}
                          </span>
                          {Number(rec.outstandingAmount) > 0 &&
                            rec.status !== "CANCELLED" &&
                            rec.status !== "WRITTEN_OFF" && (
                              <button
                                type="button"
                                onClick={() => openReminderModal(rec.id)}
                                className="inline-flex items-center gap-1 rounded border border-emerald-300 bg-emerald-50 px-2 py-1 text-xs font-medium text-emerald-800 hover:bg-emerald-100"
                              >
                                <WhatsAppIcon className="h-3.5 w-3.5" />
                                Enviar lembrete
                              </button>
                            )}
                        </div>
                      </div>
                      {rec.paymentHistory.length > 0 && (
                        <ul className="mt-2 border-t border-zinc-100 pt-2 text-xs text-zinc-600">
                          {rec.paymentHistory.map((alloc) => (
                            <li key={alloc.id} className="flex justify-between py-0.5">
                              <span>
                                Pagamento ({alloc.method}) em {formatDate(alloc.paymentDate)}{" "}
                                {alloc.reference ? `· Ref: ${alloc.reference}` : ""}
                              </span>
                              <span className="font-medium text-emerald-700">
                                + {formatMoney(alloc.amount)}
                              </span>
                            </li>
                          ))}
                        </ul>
                      )}
                    </div>
                  ))}
                </div>
              )}
              {isEditingInstallments && <div className="mt-3 flex flex-wrap justify-end gap-2">
                <button type="button" disabled={isSavingInstallments} onClick={() => setIsEditingInstallments(false)} className="rounded border border-zinc-300 px-3 py-2 text-sm text-zinc-700">Cancelar</button>
                <button type="button" disabled={isSavingInstallments} onClick={handleSaveInstallments} className="rounded bg-zinc-900 px-3 py-2 text-sm font-medium text-white disabled:opacity-50">{isSavingInstallments ? "Salvando..." : "Salvar parcelas"}</button>
              </div>}
            </div>

            {(selectedSale.status === "PENDING" ||
              selectedSale.status === "PARTIALLY_PAID" ||
              selectedSale.status === "OVERDUE") && (
              <div className="mt-6 border-t border-zinc-200 pt-5">
                <h3 className="mb-3 font-semibold text-zinc-900">
                  Registrar recebimento (total ou parcial)
                </h3>
                <form
                  onSubmit={handleRecordPayment}
                  className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6"
                >
                  <label className="text-sm text-zinc-700 lg:col-span-2">
                    Parcela
                    <select
                      className={INPUT_CLASS}
                      value={paymentReceivableId}
                      onChange={(event) => setPaymentReceivableId(event.target.value)}
                    >
                      <option value="">Alocar automaticamente (vencimento mais antigo)</option>
                      {selectedSale.receivables
                        .filter((r) => Number(r.outstandingAmount) > 0)
                        .map((r) => (
                          <option key={r.id} value={r.id}>
                            Parcela {r.installmentNumber}/{r.installmentCount} - Aberto:{" "}
                            {formatMoney(r.outstandingAmount)}
                          </option>
                        ))}
                    </select>
                  </label>
                  <label className="text-sm text-zinc-700">
                    Valor (R$)
                    <input
                      className={INPUT_CLASS}
                      type="text"
                      inputMode="decimal"
                      value={paymentAmount}
                      onChange={(event) => setPaymentAmount(event.target.value)}
                      placeholder="Ex.: 250.00"
                      required
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Método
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
                    Data
                    <input
                      type="date"
                      className={INPUT_CLASS}
                      value={paymentDate}
                      onChange={(event) => setPaymentDate(event.target.value)}
                      required
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Referência
                    <input
                      className={INPUT_CLASS}
                      value={paymentReference}
                      onChange={(event) => setPaymentReference(event.target.value)}
                      placeholder="Comprovante / NSU"
                    />
                  </label>
                  <div className="flex flex-wrap items-center gap-3 sm:col-span-2 lg:col-span-6">
                    <button
                      type="submit"
                      disabled={isPaying}
                      className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                    >
                      {isPaying ? "Registrando..." : "Registrar recebimento"}
                    </button>
                    <button
                      type="button"
                      onClick={() => openReminderModal(paymentReceivableId || null)}
                      className="inline-flex items-center gap-2 rounded-md border border-emerald-600 bg-emerald-50 px-4 py-2 text-sm font-medium text-emerald-800 hover:bg-emerald-100"
                    >
                      <WhatsAppIcon className="h-4 w-4 text-emerald-700" />
                      Enviar lembrete
                    </button>
                  </div>
                </form>
              </div>
            )}

            <div className="mt-6 border-t border-zinc-200 pt-5">
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-sm font-semibold uppercase tracking-wide text-zinc-500">
                  Histórico de lembretes
                </h3>
                <div className="flex items-center gap-2">
                  {selectedSale.status !== "CANCELLED" && selectedSale.status !== "REFUNDED" && (
                    <button
                      type="button"
                      onClick={() => openReminderModal(null)}
                      className="inline-flex items-center gap-1.5 rounded border border-emerald-300 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-800 hover:bg-emerald-100"
                    >
                      <WhatsAppIcon className="h-3.5 w-3.5" />
                      Enviar lembrete
                    </button>
                  )}
                  <Link
                    href="/reminders"
                    className="text-xs font-medium text-zinc-600 underline hover:text-zinc-900"
                  >
                    Ver todos
                  </Link>
                </div>
              </div>
              {isLoadingSaleReminders ? (
                <p className="text-xs text-zinc-500">Carregando lembretes...</p>
              ) : saleReminders.length === 0 ? (
                <p className="text-xs text-zinc-500">
                  Nenhum lembrete registrado para esta venda até o momento.
                </p>
              ) : (
                <ul className="divide-y divide-zinc-100 rounded-md border border-zinc-200">
                  {saleReminders.map((rem) => (
                    <li
                      key={rem.id}
                      className="flex flex-wrap items-start justify-between gap-3 px-3 py-2.5 text-xs"
                    >
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span
                            className={`rounded-full px-2 py-0.5 font-medium ${reminderStatusBadgeClass(
                              rem.status,
                            )}`}
                          >
                            {reminderStatusLabel(rem.status)}
                          </span>
                          <span className="font-medium text-zinc-900">
                            {rem.channel} · {rem.recipientPhone ? `+${rem.recipientPhone}` : "—"}
                          </span>
                          {rem.installmentNumber != null && (
                            <span className="text-zinc-500">
                              Parcela {rem.installmentNumber}/{rem.installmentCount}
                            </span>
                          )}
                          <span className="text-zinc-500">
                            {formatDateTime(rem.sentAt ?? rem.createdAt)}
                          </span>
                        </div>
                        {rem.messageContent && (
                          <p className="mt-1 line-clamp-2 whitespace-pre-line text-zinc-600">
                            {rem.messageContent}
                          </p>
                        )}
                        {rem.lastError && (
                          <p className="mt-1 text-red-700">Erro: {rem.lastError}</p>
                        )}
                      </div>
                      <div className="shrink-0 text-right text-zinc-500">
                        {rem.attachments.length > 0 && (
                          <p>{rem.attachments.length} anexo(s)</p>
                        )}
                        {rem.providerMessageId && (
                          <p className="font-mono text-[11px]">ID: {rem.providerMessageId}</p>
                        )}
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div className="mt-6 border-t border-zinc-200 pt-5">
              <WhatsAppMessageHistory
                token={token}
                saleId={selectedSale.id}
                refreshKey={whatsAppHistoryTick}
                pageSize={5}
              />
            </div>

            {(selectedSale.status === "DRAFT" ||
              ((selectedSale.status === "PENDING" || selectedSale.status === "OVERDUE") &&
                Number(selectedSale.allocatedAmount) === 0)) && (
              <div className="mt-6 border-t border-zinc-200 pt-5">
                <h3 className="mb-2 font-semibold text-red-800">Cancelar venda</h3>
                <form
                  onSubmit={handleRequestCancelSale}
                  className="flex flex-wrap items-end gap-3"
                >
                  <label className="flex-1 text-sm text-zinc-700">
                    Motivo do cancelamento
                    <input
                      className={INPUT_CLASS}
                      value={cancelReason}
                      onChange={(event) => setCancelReason(event.target.value)}
                      placeholder="Informe o motivo para auditoria"
                      required
                    />
                  </label>
                  <button
                    type="submit"
                    disabled={isCancelling}
                    className="rounded-md border border-red-300 bg-red-50 px-4 py-2 text-sm font-medium text-red-800 hover:bg-red-100 disabled:opacity-50"
                  >
                    {isCancelling ? "Cancelando..." : "Confirmar cancelamento"}
                  </button>
                </form>
              </div>
            )}
          </section>
        )}

        {isCreateOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
            <div className="max-h-[90vh] w-full max-w-4xl overflow-y-auto rounded-lg bg-white p-6 shadow-xl">
              <div className="mb-4 flex items-center justify-between border-b border-zinc-200 pb-3">
                <h2 className="text-xl font-semibold text-zinc-900">Nova venda</h2>
                <button
                  type="button"
                  onClick={() => setIsCreateOpen(false)}
                  className="text-sm text-zinc-500 hover:text-zinc-900"
                >
                  Fechar
                </button>
              </div>

              <form onSubmit={handleCreateSale} className="space-y-4">
                <div className="grid gap-3 sm:grid-cols-3">
                  <label className="text-sm text-zinc-700 sm:col-span-2">
                    Cliente ativo *
                    <select
                      className={INPUT_CLASS}
                      value={customerId}
                      onChange={(event) => setCustomerId(event.target.value)}
                      required
                    >
                      <option value="">Selecione um cliente</option>
                      {customers.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.colaborador} — CPF {c.cpf}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="text-sm text-zinc-700">
                    Data da venda *
                    <input
                      type="date"
                      className={INPUT_CLASS}
                      value={saleDate}
                      onChange={(event) => setSaleDate(event.target.value)}
                      required
                    />
                  </label>
                </div>

                <div className="rounded-md border border-zinc-200 p-4">
                  <div className="mb-3 flex items-center justify-between">
                    <h3 className="text-sm font-semibold text-zinc-900">Itens da venda</h3>
                    <button
                      type="button"
                      onClick={() => setLines((curr) => [...curr, { ...EMPTY_LINE }])}
                      className="rounded border border-zinc-300 px-3 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
                    >
                      + Adicionar item
                    </button>
                  </div>

                  <div className="space-y-3">
                    {lines.map((line, index) => (
                      <div
                        key={index}
                        className="grid gap-2 rounded border border-zinc-100 bg-zinc-50 p-3 sm:grid-cols-12"
                      >
                        <label className="text-xs text-zinc-700 sm:col-span-5">
                          Produto ou serviço *
                          <select
                            className={INPUT_CLASS}
                            value={line.productId}
                            onChange={(event) =>
                              handleProductSelect(index, event.target.value)
                            }
                            required
                          >
                            <option value="">Selecione...</option>
                            {products.map((p) => (
                              <option key={p.id} value={p.id}>
                                {p.name} (Estoque: {p.quantity})
                              </option>
                            ))}
                          </select>
                        </label>
                        <label className="text-xs text-zinc-700 sm:col-span-2">
                          Quantidade *
                          <input
                            className={INPUT_CLASS}
                            value={line.quantity}
                            onChange={(event) =>
                              updateLine(index, { quantity: event.target.value })
                            }
                            required
                          />
                        </label>
                        <label className="text-xs text-zinc-700 sm:col-span-2">
                          Preço unitário (R$) *
                          <input
                            className={INPUT_CLASS}
                            value={line.unitPrice}
                            onChange={(event) =>
                              updateLine(index, { unitPrice: event.target.value })
                            }
                            required
                          />
                        </label>
                        <label className="text-xs text-zinc-700 sm:col-span-2">
                          Desconto item (R$)
                          <input
                            className={INPUT_CLASS}
                            value={line.discount}
                            onChange={(event) =>
                              updateLine(index, { discount: event.target.value })
                            }
                          />
                        </label>
                        <div className="flex items-end justify-end sm:col-span-1">
                          {lines.length > 1 && (
                            <button
                              type="button"
                              onClick={() =>
                                setLines((curr) => curr.filter((_, i) => i !== index))
                              }
                              className="rounded px-2 py-2 text-xs font-medium text-red-700 hover:bg-red-50"
                            >
                              Remover
                            </button>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="grid gap-3 sm:grid-cols-3">
                  <label className="text-sm text-zinc-700">
                    Desconto geral da venda (R$)
                    <input
                      className={INPUT_CLASS}
                      value={saleDiscount}
                      onChange={(event) => setSaleDiscount(event.target.value)}
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Encargos adicionais / frete (R$)
                    <input
                      className={INPUT_CLASS}
                      value={additionalCharges}
                      onChange={(event) => setAdditionalCharges(event.target.value)}
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Modo de criação
                    <select
                      className={INPUT_CLASS}
                      value={confirmImmediately ? "CONFIRM" : "DRAFT"}
                      onChange={(event) =>
                        setConfirmImmediately(event.target.value === "CONFIRM")
                      }
                    >
                      <option value="CONFIRM">Confirmar e gerar contas a receber</option>
                      <option value="DRAFT">Salvar apenas como rascunho</option>
                    </select>
                  </label>
                </div>

                <div className="grid gap-3 rounded-md border border-zinc-200 p-4 sm:grid-cols-3">
                  <label className="text-sm text-zinc-700">
                    Número de parcelas *
                    <input
                      type="number"
                      min={1}
                      max={120}
                      className={INPUT_CLASS}
                      value={installmentCount}
                      onChange={(event) => setInstallmentCount(event.target.value)}
                      required
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    1º vencimento *
                    <input
                      type="date"
                      className={INPUT_CLASS}
                      value={firstDueDate}
                      onChange={(event) => setFirstDueDate(event.target.value)}
                      required
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Intervalo entre parcelas (dias) *
                    <input
                      type="number"
                      min={1}
                      max={365}
                      className={INPUT_CLASS}
                      value={installmentIntervalDays}
                      onChange={(event) => setInstallmentIntervalDays(event.target.value)}
                      required
                    />
                  </label>
                </div>

                <label className="block text-sm text-zinc-700">
                  Observações
                  <textarea
                    rows={2}
                    className={INPUT_CLASS}
                    value={notes}
                    onChange={(event) => setNotes(event.target.value)}
                    maxLength={1000}
                  />
                </label>

                <div className="flex justify-end gap-2 border-t border-zinc-200 pt-4">
                  <button
                    type="button"
                    onClick={() => setIsCreateOpen(false)}
                    className="rounded-md border border-zinc-300 px-4 py-2 text-sm text-zinc-700"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={isSubmitting}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                  >
                    {isSubmitting ? "Processando no backend..." : "Registrar venda"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        <ConfirmDialog
          open={confirmDraftOpen}
          title="Confirmar venda em rascunho"
          description={`Confirmar a venda de "${selectedSale?.customerName ?? ""}" irá gerar as contas a receber e movimentar o estoque. Deseja continuar?`}
          confirmLabel="Confirmar venda"
          tone="default"
          isLoading={isConfirming}
          onConfirm={handleConfirmDraft}
          onCancel={() => setConfirmDraftOpen(false)}
        />

        <ConfirmDialog
          open={confirmCancelOpen}
          title="Cancelar venda"
          description={`Esta ação é irreversível. A venda de "${selectedSale?.customerName ?? ""}" será cancelada preservando o histórico. Motivo: "${cancelReason.trim()}".`}
          confirmLabel="Confirmar cancelamento"
          tone="danger"
          isLoading={isCancelling}
          onConfirm={handleCancelSale}
          onCancel={() => setConfirmCancelOpen(false)}
        />

        <WhatsAppReminderModal
          open={reminderModalOpen}
          token={token}
          saleId={selectedSale?.id ?? null}
          initialReceivableId={reminderReceivableId}
          onClose={() => setReminderModalOpen(false)}
          onReminderCreated={() => setSaleRemindersTick((t) => t + 1)}
        />

        <WhatsAppMessageDialog
          open={whatsAppDialogOpen}
          token={token}
          customers={customers}
          sale={selectedSale}
          initialMode="DOCUMENT"
          initialUseLatestSalePdf
          onClose={() => setWhatsAppDialogOpen(false)}
          onSent={() => setWhatsAppHistoryTick((t) => t + 1)}
        />
      </main>
    </ProtectedRoute>
  );
}
