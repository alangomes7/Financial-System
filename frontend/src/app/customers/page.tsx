"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormErrorSummary } from "@/components/form-controls";
import { ProtectedRoute } from "@/components/protected-route";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { firstFieldError, requiredField, validEmail } from "@/lib/validation";
import { canManageMasterData } from "@/lib/permissions";
import {
  Customer,
  CustomerRequest,
  fetchCustomers,
  createCustomer,
  updateCustomer,
  deactivateCustomer,
} from "@/lib/customers";
import {
  fetchReminders,
  Reminder,
  reminderStatusBadgeClass,
  reminderStatusLabel,
} from "@/lib/reminders";

const EMPTY_FORM: CustomerRequest = {
  colaborador: "",
  numeroContato: "",
  cpf: "",
  rg: "",
  emailGoogleDrive: "",
  cep: "",
  rua: "",
  numeroEndereco: "",
  complemento: "",
  bairro: "",
  cidade: "",
  uf: "",
  ctf: "",
  criatorio: "",
};

export default function CustomersPage() {
  const { token, account } = useAuth();
  const canManage = canManageMasterData(account);

  const [customers, setCustomers] = useState<Customer[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [activeFilter, setActiveFilter] = useState<"ALL" | "ACTIVE" | "INACTIVE">("ALL");
  const [sort, setSort] = useState("createdAt,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedCustomer, setSelectedCustomer] = useState<Customer | null>(null);
  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingCustomer, setEditingCustomer] = useState<Customer | null>(null);
  const [formData, setFormData] = useState<CustomerRequest>(EMPTY_FORM);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [customerToDeactivate, setCustomerToDeactivate] = useState<Customer | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);
  const [customerReminders, setCustomerReminders] = useState<Reminder[]>([]);
  const [isLoadingCustomerReminders, setIsLoadingCustomerReminders] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    const activeParam =
      activeFilter === "ALL" ? undefined : activeFilter === "ACTIVE" ? true : false;

    fetchCustomers(token, {
      search,
      active: activeParam,
      page,
      size: 10,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setCustomers(result.content);
        setTotalElements(result.totalElements);
        setTotalPages(result.totalPages);
        setLoadError(null);
        setIsLoading(false);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setLoadError(extractAuthErrorMessage(err));
        setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token, search, activeFilter, page, sort, refreshTick]);

  useEffect(() => {
    if (!token || !selectedCustomer?.id) {
      return;
    }
    let cancelled = false;
    fetchReminders(token, { customerId: selectedCustomer.id, size: 5, sort: "createdAt,desc" })
      .then((res) => {
        if (cancelled) return;
        setCustomerReminders(res.content);
        setIsLoadingCustomerReminders(false);
      })
      .catch(() => {
        if (cancelled) return;
        setIsLoadingCustomerReminders(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, selectedCustomer?.id]);

  const openCreateForm = () => {
    setEditingCustomer(null);
    setFormData(EMPTY_FORM);
    setFormError(null);
    setIsFormOpen(true);
  };

  const openEditForm = (customer: Customer) => {
    setEditingCustomer(customer);
    setFormData({
      colaborador: customer.colaborador || "",
      numeroContato: customer.numeroContato || "",
      cpf: customer.cpf || "",
      rg: customer.rg || "",
      emailGoogleDrive: customer.emailGoogleDrive || "",
      cep: customer.cep || "",
      rua: customer.rua || "",
      numeroEndereco: customer.numeroEndereco || "",
      complemento: customer.complemento || "",
      bairro: customer.bairro || "",
      cidade: customer.cidade || "",
      uf: customer.uf || "",
      ctf: customer.ctf || "",
      criatorio: customer.criatorio || "",
    });
    setFormError(null);
    setIsFormOpen(true);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const validationError = firstFieldError({
      colaborador: requiredField(formData.colaborador, "Nome do cliente") ?? "",
      email: validEmail(formData.emailGoogleDrive) ?? "",
    });
    if (!token || validationError) {
      setFormError(validationError ?? "Sessão expirada. Entre novamente.");
      toast.error(validationError ?? "Sessão expirada. Entre novamente.");
      return;
    }

    const trimmedCriatorio = formData.criatorio?.trim() || "";
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (trimmedCriatorio && !uuidRegex.test(trimmedCriatorio)) {
      const msg = "ID do Criatório deve estar no formato UUID válido (ex.: 123e4567-e89b-12d3-a456-426614174000).";
      setFormError(msg);
      toast.error(msg);
      return;
    }

    const request: CustomerRequest = {
      ...formData,
      complemento: formData.complemento?.trim() || null,
      ctf: formData.ctf?.trim() || null,
      criatorio: trimmedCriatorio || null,
    };

    setIsSubmitting(true);
    try {
      if (editingCustomer) {
        const updated = await updateCustomer(token, editingCustomer.id, request);
        toast.success("Cliente atualizado com sucesso.");
        if (selectedCustomer?.id === updated.id) {
          setSelectedCustomer(updated);
        }
      } else {
        await createCustomer(token, request);
        toast.success("Cliente cadastrado com sucesso.");
      }
      setIsFormOpen(false);
      triggerReload();
    } catch (err) {
      const message = extractAuthErrorMessage(err);
      setFormError(message);
      toast.error(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!token || !customerToDeactivate) return;
    setIsDeactivating(true);
    try {
      const updated = await deactivateCustomer(token, customerToDeactivate.id);
      toast.info(`Cliente "${updated.colaborador || "sem nome"}" desativado.`);
      if (selectedCustomer?.id === updated.id) {
        setSelectedCustomer(updated);
      }
      setCustomerToDeactivate(null);
      triggerReload();
    } catch (err) {
      toast.error(extractAuthErrorMessage(err));
    } finally {
      setIsDeactivating(false);
    }
  };

  return (
    <ProtectedRoute>
      <main
        id="main-content"
        className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-8 px-6 py-10"
      >
        <header className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-200 pb-6">
          <div>
            <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-zinc-500">
              <Link href="/" className="hover:text-zinc-800">
                Painel Financeiro
              </Link>
              <span>/</span>
              <span className="text-zinc-800">Clientes</span>
            </div>
            <h1 className="mt-1 text-3xl font-semibold tracking-tight text-zinc-900">
              Gestão de Clientes
            </h1>
          </div>
          <div className="flex items-center gap-4">
            {canManage ? (
              <button
                type="button"
                onClick={openCreateForm}
                className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-zinc-800"
              >
                Novo Cliente
              </button>
            ) : null}
          </div>
        </header>

        {/* Filters */}
        <section className="flex flex-wrap items-end gap-4 rounded-lg border border-zinc-200 bg-white p-4 shadow-sm">
          <div className="min-w-[220px] flex-1">
            <label htmlFor="customer-search" className="block text-xs font-medium text-zinc-700">
              Buscar por nome, CPF ou e-mail
            </label>
            <input
              id="customer-search"
              type="text"
              value={search}
              onChange={(e) => {
                setIsLoading(true);
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Digite para filtrar..."
              className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm text-zinc-900 focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900"
            />
          </div>

          <div>
            <label htmlFor="status-filter" className="block text-xs font-medium text-zinc-700">
              Status
            </label>
            <select
              id="status-filter"
              value={activeFilter}
              onChange={(e) => {
                setIsLoading(true);
                setActiveFilter(e.target.value as "ALL" | "ACTIVE" | "INACTIVE");
                setPage(0);
              }}
              className="mt-1 block rounded-md border border-zinc-300 bg-white px-3 py-1.5 text-sm text-zinc-900 focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900"
            >
              <option value="ALL">Todos</option>
              <option value="ACTIVE">Ativos</option>
              <option value="INACTIVE">Inativos</option>
            </select>
          </div>

          <div>
            <label htmlFor="sort-order" className="block text-xs font-medium text-zinc-700">
              Ordenar por
            </label>
            <select
              id="sort-order"
              value={sort}
              onChange={(e) => {
                setIsLoading(true);
                setSort(e.target.value);
                setPage(0);
              }}
              className="mt-1 block rounded-md border border-zinc-300 bg-white px-3 py-1.5 text-sm text-zinc-900 focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900"
            >
              <option value="createdAt,desc">Mais recentes</option>
              <option value="colaborador,asc">Nome (A-Z)</option>
              <option value="colaborador,desc">Nome (Z-A)</option>
            </select>
          </div>
        </section>

        {/* Create / Edit Modal Form */}
        {isFormOpen && (
          <section className="rounded-lg border border-zinc-300 bg-zinc-50 p-6 shadow-sm">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-lg font-semibold text-zinc-900">
                {editingCustomer ? "Editar Cliente" : "Cadastrar Novo Cliente"}
              </h2>
              <button
                type="button"
                onClick={() => setIsFormOpen(false)}
                className="text-xs font-medium text-zinc-500 hover:text-zinc-800"
              >
                Cancelar
              </button>
            </div>
            <FormErrorSummary message={formError} />
            <form onSubmit={handleSave} className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label
                  htmlFor="customer-name"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Nome completo *
                </label>
                <input
                  id="customer-name"
                  aria-label="Nome completo *"
                  type="text"
                  required
                  value={formData.colaborador}
                  onChange={(e) => setFormData({ ...formData, colaborador: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-cpf"
                  className="block text-xs font-medium text-zinc-700"
                >
                  CPF *
                </label>
                <input
                  id="customer-cpf"
                  aria-label="CPF *"
                  type="text"
                  required
                  maxLength={14}
                  placeholder="000.000.000-00"
                  value={formData.cpf}
                  onChange={(e) => setFormData({ ...formData, cpf: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-rg"
                  className="block text-xs font-medium text-zinc-700"
                >
                  RG *
                </label>
                <input
                  id="customer-rg"
                  aria-label="RG *"
                  type="text"
                  required
                  value={formData.rg}
                  onChange={(e) => setFormData({ ...formData, rg: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-email"
                  className="block text-xs font-medium text-zinc-700"
                >
                  E-mail Google Drive * (Gmail recomendado)
                </label>
                <input
                  id="customer-email"
                  aria-label="E-mail Google Drive"
                  type="email"
                  required
                  value={formData.emailGoogleDrive}
                  onChange={(e) =>
                    setFormData({ ...formData, emailGoogleDrive: e.target.value })
                  }
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-phone"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Telefone *
                </label>
                <input
                  id="customer-phone"
                  aria-label="Telefone *"
                  type="text"
                  required
                  maxLength={30}
                  placeholder="(11) 99999-9999"
                  value={formData.numeroContato}
                  onChange={(e) => setFormData({ ...formData, numeroContato: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-cep"
                  className="block text-xs font-medium text-zinc-700"
                >
                  CEP *
                </label>
                <input
                  id="customer-cep"
                  aria-label="CEP *"
                  type="text"
                  required
                  maxLength={9}
                  placeholder="00000-000"
                  value={formData.cep}
                  onChange={(e) => setFormData({ ...formData, cep: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div className="sm:col-span-2">
                <label
                  htmlFor="customer-street"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Rua *
                </label>
                <input
                  id="customer-street"
                  aria-label="Rua *"
                  type="text"
                  required
                  value={formData.rua}
                  onChange={(e) => setFormData({ ...formData, rua: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-address-number"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Número do endereço *
                </label>
                <input
                  id="customer-address-number"
                  aria-label="Número do endereço *"
                  type="text"
                  required
                  value={formData.numeroEndereco}
                  onChange={(e) => setFormData({ ...formData, numeroEndereco: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-complement"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Complemento
                </label>
                <input
                  id="customer-complement"
                  type="text"
                  value={formData.complemento || ""}
                  onChange={(e) => setFormData({ ...formData, complemento: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-neighborhood"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Bairro *
                </label>
                <input
                  id="customer-neighborhood"
                  aria-label="Bairro *"
                  type="text"
                  required
                  value={formData.bairro}
                  onChange={(e) => setFormData({ ...formData, bairro: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-city"
                  className="block text-xs font-medium text-zinc-700"
                >
                  Cidade *
                </label>
                <input
                  id="customer-city"
                  aria-label="Cidade *"
                  type="text"
                  required
                  value={formData.cidade}
                  onChange={(e) => setFormData({ ...formData, cidade: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-state"
                  className="block text-xs font-medium text-zinc-700"
                >
                  UF *
                </label>
                <input
                  id="customer-state"
                  aria-label="UF *"
                  type="text"
                  required
                  maxLength={2}
                  value={formData.uf}
                  onChange={(e) =>
                    setFormData({ ...formData, uf: e.target.value.toUpperCase() })
                  }
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div>
                <label
                  htmlFor="customer-ctf"
                  className="block text-xs font-medium text-zinc-700"
                >
                  CTF
                </label>
                <input
                  id="customer-ctf"
                  type="text"
                  value={formData.ctf || ""}
                  onChange={(e) => setFormData({ ...formData, ctf: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div className="sm:col-span-2">
                <label
                  htmlFor="customer-breeder-id"
                  className="block text-xs font-medium text-zinc-700"
                >
                  ID do Criatório (opcional)
                </label>
                <input
                  id="customer-breeder-id"
                  type="text"
                  value={formData.criatorio || ""}
                  onChange={(e) => setFormData({ ...formData, criatorio: e.target.value })}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </div>

              <div className="flex justify-end gap-2 sm:col-span-2">
                <button
                  type="button"
                  onClick={() => setIsFormOpen(false)}
                  className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting}
                  className="rounded-md bg-zinc-900 px-4 py-2 text-xs font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                >
                  {isSubmitting ? "Salvando..." : "Salvar Cliente"}
                </button>
              </div>
            </form>
          </section>
        )}

        {/* Selected Customer Details Panel */}
        {selectedCustomer && (
          <section className="rounded-lg border border-zinc-200 bg-white p-6 shadow-sm">
            <div className="flex items-start justify-between">
              <div>
                <span
                  className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${
                    selectedCustomer.active
                      ? "bg-emerald-100 text-emerald-800"
                      : "bg-zinc-200 text-zinc-700"
                  }`}
                >
                  {selectedCustomer.active ? "Ativo" : "Inativo"}
                </span>
                <h2 className="mt-2 text-xl font-semibold text-zinc-900">
                  {selectedCustomer.colaborador || "Nome não informado"}
                </h2>
                <p className="text-xs text-zinc-500">
                  CPF: {selectedCustomer.cpf || "Não informado"}
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  setSelectedCustomer(null);
                  setCustomerReminders([]);
                }}
                className="text-xs font-medium text-zinc-500 hover:text-zinc-800"
              >
                Fechar detalhes
              </button>
            </div>

            <dl className="mt-4 grid grid-cols-1 gap-3 border-t border-zinc-100 pt-4 text-sm sm:grid-cols-2">
              <div>
                <dt className="text-xs font-medium text-zinc-500">RG</dt>
                <dd className="text-zinc-900">{selectedCustomer.rg || "—"}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-zinc-500">Telefone</dt>
                <dd className="text-zinc-900">{selectedCustomer.numeroContato || "—"}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-zinc-500">E-mail Google Drive</dt>
                <dd className="text-zinc-900">{selectedCustomer.emailGoogleDrive || "—"}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-zinc-500">Endereço</dt>
                <dd className="text-zinc-900">
                  {[selectedCustomer.rua, selectedCustomer.numeroEndereco, selectedCustomer.complemento]
                    .filter(Boolean)
                    .join(", ") || "—"}
                </dd>
                <dd className="text-zinc-600">
                  {[selectedCustomer.bairro, selectedCustomer.cidade, selectedCustomer.uf]
                    .filter(Boolean)
                    .join(" - ") || "—"}
                </dd>
                <dd className="text-zinc-600">CEP: {selectedCustomer.cep || "—"}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-zinc-500">CTF</dt>
                <dd className="text-zinc-900">{selectedCustomer.ctf || "—"}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-zinc-500">Criatório (ID)</dt>
                <dd className="text-zinc-900">{selectedCustomer.criatorio || "—"}</dd>
              </div>
            </dl>

            <div className="mt-5 border-t border-zinc-100 pt-4">
              <div className="mb-2 flex items-center justify-between">
                <h3 className="text-xs font-semibold uppercase tracking-wide text-zinc-500">
                  Histórico recente de lembretes
                </h3>
                <Link
                  href="/reminders"
                  className="text-xs font-medium text-zinc-600 underline hover:text-zinc-900"
                >
                  Ver todos os lembretes
                </Link>
              </div>
              {isLoadingCustomerReminders ? (
                <p className="text-xs text-zinc-500">Carregando lembretes...</p>
              ) : customerReminders.length === 0 ? (
                <p className="text-xs text-zinc-500">
                  Nenhum lembrete enviado para este cliente.
                </p>
              ) : (
                <ul className="divide-y divide-zinc-100 rounded-md border border-zinc-200">
                  {customerReminders.map((rem) => (
                    <li
                      key={rem.id}
                      className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 text-xs"
                    >
                      <div className="flex flex-wrap items-center gap-2">
                        <span
                          className={`rounded-full px-2 py-0.5 font-medium ${reminderStatusBadgeClass(
                            rem.status,
                          )}`}
                        >
                          {reminderStatusLabel(rem.status)}
                        </span>
                        <span className="font-medium text-zinc-900">
                          {rem.channel} {rem.recipientPhone ? `(+${rem.recipientPhone})` : ""}
                        </span>
                        <span className="text-zinc-500">
                          {new Date(rem.sentAt ?? rem.createdAt).toLocaleString("pt-BR")}
                        </span>
                      </div>
                      <span className="text-zinc-500">
                        {rem.attachments.length > 0 ? `${rem.attachments.length} anexo(s)` : "Sem anexos"}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        )}

        {/* Customer List */}
        <section className="rounded-lg border border-zinc-200 bg-white shadow-sm">
          {isLoading ? (
            <div className="p-8 text-center text-sm text-zinc-500">Carregando clientes...</div>
          ) : loadError ? (
            <div className="p-8 text-center text-sm text-red-600">{loadError}</div>
          ) : customers.length === 0 ? (
            <div className="p-8 text-center text-sm text-zinc-500">
              Nenhum cliente encontrado para os filtros selecionados.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-zinc-200 bg-zinc-50 text-xs font-semibold uppercase tracking-wide text-zinc-600">
                    <th className="px-4 py-3">Nome</th>
                    <th className="px-4 py-3">CPF</th>
                    <th className="px-4 py-3">Contato</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-200">
                  {customers.map((customer) => (
                    <tr key={customer.id} className="hover:bg-zinc-50">
                      <td className="px-4 py-3 font-medium text-zinc-900">
                        {customer.colaborador || "—"}
                      </td>
                      <td className="px-4 py-3 text-zinc-600">{customer.cpf || "—"}</td>
                      <td className="px-4 py-3 text-zinc-600">
                        {customer.emailGoogleDrive || customer.numeroContato || "—"}
                      </td>
                      <td className="px-4 py-3">
                        <span
                          className={`inline-block rounded-full px-2 py-0.5 text-xs font-medium ${
                            customer.active
                              ? "bg-emerald-100 text-emerald-800"
                              : "bg-zinc-200 text-zinc-700"
                          }`}
                        >
                          {customer.active ? "Ativo" : "Inativo"}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedCustomer(customer);
                              setCustomerReminders([]);
                              setIsLoadingCustomerReminders(true);
                            }}
                            className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                          >
                            Ver
                          </button>
                          {canManage ? (
                            <button
                              type="button"
                              onClick={() => openEditForm(customer)}
                              className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                            >
                              Editar
                            </button>
                          ) : null}
                          {canManage && customer.active && (
                            <button
                              type="button"
                              onClick={() => setCustomerToDeactivate(customer)}
                              className="rounded border border-red-200 bg-red-50 px-2.5 py-1 text-xs font-medium text-red-700 hover:bg-red-100"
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

          {/* Pagination Footer */}
          {totalPages > 1 && (
            <div className="flex items-center justify-between border-t border-zinc-200 px-4 py-3 text-xs text-zinc-600">
              <span>
                Total de {totalElements} registro(s) — Página {page + 1} de {totalPages}
              </span>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={page <= 0}
                  onClick={() => {
                    setIsLoading(true);
                    setPage((p) => Math.max(0, p - 1));
                  }}
                  className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
                >
                  Anterior
                </button>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => {
                    setIsLoading(true);
                    setPage((p) => p + 1);
                  }}
                  className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
                >
                  Próxima
                </button>
              </div>
            </div>
          )}
        </section>

        <ConfirmDialog
          open={Boolean(customerToDeactivate)}
          title="Desativar cliente"
          description={`Deseja desativar o cliente "${customerToDeactivate?.colaborador || "sem nome"}"? O histórico de vendas e recebíveis será preservado.`}
          confirmLabel="Desativar cliente"
          tone="danger"
          isLoading={isDeactivating}
          onConfirm={handleConfirmDeactivate}
          onCancel={() => setCustomerToDeactivate(null)}
        />
      </main>
    </ProtectedRoute>
  );
}
