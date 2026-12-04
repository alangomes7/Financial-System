"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormErrorSummary } from "@/components/form-controls";
import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { firstFieldError, requiredField, validEmail } from "@/lib/validation";
import { canManageMasterData } from "@/lib/permissions";
import {
  createSupplier,
  deactivateSupplier,
  fetchSupplierById,
  fetchSuppliers,
  Supplier,
  SupplierPaymentMethod,
  SupplierRequest,
  updateSupplier,
} from "@/lib/suppliers";

type SupplierFormData = Omit<
  SupplierRequest,
  "preferredPaymentMethod" | "defaultPaymentTermDays"
> & {
  preferredPaymentMethod: SupplierPaymentMethod | "";
  defaultPaymentTermDays: string;
};

const EMPTY_FORM: SupplierFormData = {
  legalName: "",
  tradeName: "",
  taxDocument: "",
  contactName: "",
  email: "",
  phone: "",
  cep: "",
  street: "",
  addressNumber: "",
  complement: "",
  neighborhood: "",
  city: "",
  state: "",
  bankName: "",
  bankBranch: "",
  bankAccount: "",
  pixKey: "",
  preferredPaymentMethod: "",
  defaultPaymentTermDays: "",
  notes: "",
};

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

export default function SuppliersPage() {
  const { token, account } = useAuth();
  const canManage = canManageMasterData(account);

  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [activeFilter, setActiveFilter] = useState<"ALL" | "ACTIVE" | "INACTIVE">("ALL");
  const [sort, setSort] = useState("createdAt,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedSupplier, setSelectedSupplier] = useState<Supplier | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingSupplier, setEditingSupplier] = useState<Supplier | null>(null);
  const [formData, setFormData] = useState<SupplierFormData>(EMPTY_FORM);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [supplierToDeactivate, setSupplierToDeactivate] = useState<Supplier | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;
    const active = activeFilter === "ALL" ? undefined : activeFilter === "ACTIVE";

    fetchSuppliers(token, { search, active, page, size: 10, sort })
      .then((result) => {
        if (cancelled) return;
        setSuppliers(result.content);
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
  }, [token, canManage, search, activeFilter, page, sort, refreshTick]);

  const openCreateForm = () => {
    setEditingSupplier(null);
    setFormData(EMPTY_FORM);
    setFormError(null);
    setIsFormOpen(true);
  };

  const openEditForm = (supplier: Supplier) => {
    setEditingSupplier(supplier);
    setFormData({
      legalName: supplier.legalName,
      tradeName: supplier.tradeName || "",
      taxDocument: supplier.taxDocument || "",
      contactName: supplier.contactName || "",
      email: supplier.email || "",
      phone: supplier.phone || "",
      cep: supplier.cep || "",
      street: supplier.street || "",
      addressNumber: supplier.addressNumber || "",
      complement: supplier.complement || "",
      neighborhood: supplier.neighborhood || "",
      city: supplier.city || "",
      state: supplier.state || "",
      bankName: supplier.bankName || "",
      bankBranch: supplier.bankBranch || "",
      bankAccount: supplier.bankAccount || "",
      pixKey: supplier.pixKey || "",
      preferredPaymentMethod: supplier.preferredPaymentMethod || "",
      defaultPaymentTermDays:
        supplier.defaultPaymentTermDays === null ? "" : String(supplier.defaultPaymentTermDays),
      notes: supplier.notes || "",
    });
    setFormError(null);
    setIsFormOpen(true);
  };

  const handleSave = async (event: React.FormEvent) => {
    event.preventDefault();
    const validationError = firstFieldError({
      legalName: requiredField(formData.legalName, "Razão social") ?? "",
      email: validEmail(formData.email) ?? "",
    });
    if (!token || validationError) {
      setFormError(validationError ?? "Sessão expirada. Entre novamente.");
      toast.error(validationError ?? "Sessão expirada. Entre novamente.");
      return;
    }

    const request: SupplierRequest = {
      legalName: formData.legalName.trim(),
      tradeName: formData.tradeName?.trim() || null,
      taxDocument: formData.taxDocument?.trim() || null,
      contactName: formData.contactName?.trim() || null,
      email: formData.email?.trim() || null,
      phone: formData.phone?.trim() || null,
      cep: formData.cep?.trim() || null,
      street: formData.street?.trim() || null,
      addressNumber: formData.addressNumber?.trim() || null,
      complement: formData.complement?.trim() || null,
      neighborhood: formData.neighborhood?.trim() || null,
      city: formData.city?.trim() || null,
      state: formData.state?.trim().toUpperCase() || null,
      bankName: formData.bankName?.trim() || null,
      bankBranch: formData.bankBranch?.trim() || null,
      bankAccount: formData.bankAccount?.trim() || null,
      pixKey: formData.pixKey?.trim() || null,
      preferredPaymentMethod: formData.preferredPaymentMethod || null,
      defaultPaymentTermDays:
        formData.defaultPaymentTermDays === "" || formData.defaultPaymentTermDays === undefined
          ? null
          : Number(formData.defaultPaymentTermDays),
      notes: formData.notes?.trim() || null,
    };

    setIsSubmitting(true);
    try {
      if (editingSupplier) {
        const updated = await updateSupplier(token, editingSupplier.id, request);
        toast.success("Fornecedor atualizado com sucesso.");
        if (selectedSupplier?.id === updated.id) setSelectedSupplier(updated);
      } else {
        await createSupplier(token, request);
        toast.success("Fornecedor cadastrado com sucesso.");
      }
      setIsFormOpen(false);
      triggerReload();
    } catch (error) {
      const message = extractAuthErrorMessage(error);
      setFormError(message);
      toast.error(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleView = async (supplier: Supplier) => {
    if (!token) return;
    setSelectedSupplier(null);
    setDetailError(null);
    setDetailLoading(true);
    try {
      setSelectedSupplier(await fetchSupplierById(token, supplier.id));
    } catch (error) {
      setDetailError(extractAuthErrorMessage(error));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!token || !supplierToDeactivate) return;
    setIsDeactivating(true);
    try {
      const updated = await deactivateSupplier(token, supplierToDeactivate.id);
      toast.info(`Fornecedor "${updated.legalName}" desativado.`);
      if (selectedSupplier?.id === updated.id) setSelectedSupplier(updated);
      setSupplierToDeactivate(null);
      triggerReload();
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsDeactivating(false);
    }
  };

  return (
    <ProtectedRoute>
      {!canManage ? (
        <main
          id="main-content"
          className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-6 px-6 py-10"
        >
          <header className="flex items-center justify-between border-b border-zinc-200 pb-6">
            <div>
              <Link href="/" className="text-xs font-medium text-zinc-500 hover:text-zinc-800">
                Painel Financeiro
              </Link>
              <h1 className="mt-1 text-3xl font-semibold tracking-tight text-zinc-900">
                Fornecedores
              </h1>
            </div>
            <UserNav />
          </header>
          <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
            Apenas administradores e superusuários podem gerenciar fornecedores.
          </p>
        </main>
      ) : (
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
                <span className="text-zinc-800">Fornecedores</span>
              </div>
              <h1 className="mt-1 text-3xl font-semibold tracking-tight text-zinc-900">
                Gestão de Fornecedores
              </h1>
            </div>
            <div className="flex items-center gap-4">
              <button
                type="button"
                onClick={openCreateForm}
                className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-zinc-800"
              >
                Novo Fornecedor
              </button>
              <UserNav />
            </div>
          </header>

          <section className="flex flex-wrap items-end gap-4 rounded-lg border border-zinc-200 bg-white p-4 shadow-sm">
            <div className="min-w-[220px] flex-1">
              <label htmlFor="supplier-search" className="block text-xs font-medium text-zinc-700">
                Buscar por nome, documento, contato ou e-mail
              </label>
              <input
                id="supplier-search"
                type="search"
                value={search}
                onChange={(event) => {
                  setIsLoading(true);
                  setSearch(event.target.value);
                  setPage(0);
                }}
                placeholder="Digite para filtrar..."
                className={INPUT_CLASS}
              />
            </div>
            <div>
              <label htmlFor="supplier-status" className="block text-xs font-medium text-zinc-700">
                Status
              </label>
              <select
                id="supplier-status"
                value={activeFilter}
                onChange={(event) => {
                  setIsLoading(true);
                  setActiveFilter(event.target.value as "ALL" | "ACTIVE" | "INACTIVE");
                  setPage(0);
                }}
                className={INPUT_CLASS}
              >
                <option value="ALL">Todos</option>
                <option value="ACTIVE">Ativos</option>
                <option value="INACTIVE">Inativos</option>
              </select>
            </div>
            <div>
              <label htmlFor="supplier-sort" className="block text-xs font-medium text-zinc-700">
                Ordenar por
              </label>
              <select
                id="supplier-sort"
                value={sort}
                onChange={(event) => {
                  setIsLoading(true);
                  setSort(event.target.value);
                  setPage(0);
                }}
                className={INPUT_CLASS}
              >
                <option value="createdAt,desc">Mais recentes</option>
                <option value="legalName,asc">Nome (A-Z)</option>
                <option value="legalName,desc">Nome (Z-A)</option>
                <option value="tradeName,asc">Nome fantasia (A-Z)</option>
              </select>
            </div>
          </section>

          {isFormOpen && (
            <section className="rounded-lg border border-zinc-300 bg-zinc-50 p-6 shadow-sm">
              <div className="mb-4 flex items-center justify-between">
                <h2 className="text-lg font-semibold text-zinc-900">
                  {editingSupplier ? "Editar Fornecedor" : "Cadastrar Fornecedor"}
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
                <div>
                  <label htmlFor="legal-name" className="block text-xs font-medium text-zinc-700">
                    Razão social *
                  </label>
                  <input
                    id="legal-name"
                    required
                    maxLength={255}
                    value={formData.legalName}
                    onChange={(event) =>
                      setFormData({ ...formData, legalName: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="trade-name" className="block text-xs font-medium text-zinc-700">
                    Nome fantasia
                  </label>
                  <input
                    id="trade-name"
                    maxLength={255}
                    value={formData.tradeName || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, tradeName: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="tax-document" className="block text-xs font-medium text-zinc-700">
                    CPF/CNPJ
                  </label>
                  <input
                    id="tax-document"
                    maxLength={18}
                    placeholder="CPF ou CNPJ"
                    value={formData.taxDocument || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, taxDocument: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="contact-name" className="block text-xs font-medium text-zinc-700">
                    Pessoa de contato
                  </label>
                  <input
                    id="contact-name"
                    maxLength={150}
                    value={formData.contactName || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, contactName: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-email" className="block text-xs font-medium text-zinc-700">
                    E-mail
                  </label>
                  <input
                    id="supplier-email"
                    type="email"
                    maxLength={255}
                    value={formData.email || ""}
                    onChange={(event) => setFormData({ ...formData, email: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-phone" className="block text-xs font-medium text-zinc-700">
                    Telefone
                  </label>
                  <input
                    id="supplier-phone"
                    type="tel"
                    maxLength={50}
                    value={formData.phone || ""}
                    onChange={(event) => setFormData({ ...formData, phone: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-cep" className="block text-xs font-medium text-zinc-700">
                    CEP
                  </label>
                  <input
                    id="supplier-cep"
                    maxLength={9}
                    placeholder="00000-000"
                    value={formData.cep || ""}
                    onChange={(event) => setFormData({ ...formData, cep: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-street" className="block text-xs font-medium text-zinc-700">
                    Rua
                  </label>
                  <input
                    id="supplier-street"
                    maxLength={255}
                    value={formData.street || ""}
                    onChange={(event) => setFormData({ ...formData, street: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-number" className="block text-xs font-medium text-zinc-700">
                    Número
                  </label>
                  <input
                    id="supplier-number"
                    maxLength={30}
                    value={formData.addressNumber || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, addressNumber: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-complement" className="block text-xs font-medium text-zinc-700">
                    Complemento
                  </label>
                  <input
                    id="supplier-complement"
                    maxLength={255}
                    value={formData.complement || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, complement: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-neighborhood" className="block text-xs font-medium text-zinc-700">
                    Bairro
                  </label>
                  <input
                    id="supplier-neighborhood"
                    maxLength={120}
                    value={formData.neighborhood || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, neighborhood: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-city" className="block text-xs font-medium text-zinc-700">
                    Cidade
                  </label>
                  <input
                    id="supplier-city"
                    maxLength={120}
                    value={formData.city || ""}
                    onChange={(event) => setFormData({ ...formData, city: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-state" className="block text-xs font-medium text-zinc-700">
                    UF
                  </label>
                  <input
                    id="supplier-state"
                    maxLength={2}
                    value={formData.state || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, state: event.target.value.toUpperCase() })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <h3 className="text-sm font-semibold text-zinc-800 sm:col-span-2">
                  Dados para pagamento
                </h3>
                <div>
                  <label htmlFor="supplier-bank-name" className="block text-xs font-medium text-zinc-700">
                    Banco
                  </label>
                  <input
                    id="supplier-bank-name"
                    maxLength={120}
                    value={formData.bankName || ""}
                    onChange={(event) => setFormData({ ...formData, bankName: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-bank-branch" className="block text-xs font-medium text-zinc-700">
                    Agência
                  </label>
                  <input
                    id="supplier-bank-branch"
                    maxLength={30}
                    value={formData.bankBranch || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, bankBranch: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-bank-account" className="block text-xs font-medium text-zinc-700">
                    Conta
                  </label>
                  <input
                    id="supplier-bank-account"
                    maxLength={50}
                    value={formData.bankAccount || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, bankAccount: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-pix-key" className="block text-xs font-medium text-zinc-700">
                    Chave PIX
                  </label>
                  <input
                    id="supplier-pix-key"
                    maxLength={255}
                    value={formData.pixKey || ""}
                    onChange={(event) => setFormData({ ...formData, pixKey: event.target.value })}
                    className={INPUT_CLASS}
                  />
                </div>
                <div>
                  <label htmlFor="supplier-payment-method" className="block text-xs font-medium text-zinc-700">
                    Forma de pagamento preferida
                  </label>
                  <select
                    id="supplier-payment-method"
                    value={formData.preferredPaymentMethod || ""}
                    onChange={(event) =>
                      setFormData({
                        ...formData,
                        preferredPaymentMethod:
                          (event.target.value as SupplierPaymentMethod | "") || "",
                      })
                    }
                    className={INPUT_CLASS}
                  >
                    <option value="">Não informado</option>
                    <option value="PIX">PIX</option>
                    <option value="BANK_TRANSFER">Transferência bancária</option>
                    <option value="BOLETO">Boleto</option>
                    <option value="CASH">Dinheiro</option>
                    <option value="OTHER">Outro</option>
                  </select>
                </div>
                <div>
                  <label htmlFor="supplier-payment-terms" className="block text-xs font-medium text-zinc-700">
                    Prazo padrão (dias)
                  </label>
                  <input
                    id="supplier-payment-terms"
                    type="number"
                    min={0}
                    max={365}
                    value={formData.defaultPaymentTermDays || ""}
                    onChange={(event) =>
                      setFormData({ ...formData, defaultPaymentTermDays: event.target.value })
                    }
                    className={INPUT_CLASS}
                  />
                </div>
                <div className="sm:col-span-2">
                  <label htmlFor="supplier-notes" className="block text-xs font-medium text-zinc-700">
                    Observações
                  </label>
                  <textarea
                    id="supplier-notes"
                    maxLength={1000}
                    rows={3}
                    value={formData.notes || ""}
                    onChange={(event) => setFormData({ ...formData, notes: event.target.value })}
                    className={INPUT_CLASS}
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
                    {isSubmitting ? "Salvando..." : "Salvar Fornecedor"}
                  </button>
                </div>
              </form>
            </section>
          )}

          {detailLoading && (
            <p className="rounded-lg border border-zinc-200 bg-white p-6 text-sm text-zinc-500">
              Carregando detalhes do fornecedor...
            </p>
          )}
          {detailError && (
            <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
              {detailError}
            </p>
          )}
          {selectedSupplier && (
            <section className="rounded-lg border border-zinc-200 bg-white p-6 shadow-sm">
              <div className="flex items-start justify-between">
                <div>
                  <span
                    className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${
                      selectedSupplier.active
                        ? "bg-emerald-100 text-emerald-800"
                        : "bg-zinc-200 text-zinc-700"
                    }`}
                  >
                    {selectedSupplier.active ? "Ativo" : "Inativo"}
                  </span>
                  <h2 className="mt-2 text-xl font-semibold text-zinc-900">
                    {selectedSupplier.legalName}
                  </h2>
                  <p className="text-xs text-zinc-500">
                    {selectedSupplier.tradeName || "Nome fantasia não informado"} · CPF/CNPJ:{" "}
                    {selectedSupplier.taxDocument || "Não informado"}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setSelectedSupplier(null)}
                  className="text-xs font-medium text-zinc-500 hover:text-zinc-800"
                >
                  Fechar detalhes
                </button>
              </div>
              <dl className="mt-4 grid grid-cols-1 gap-3 border-t border-zinc-100 pt-4 text-sm sm:grid-cols-2">
                <Detail label="Contato" value={selectedSupplier.contactName} />
                <Detail label="E-mail" value={selectedSupplier.email} />
                <Detail label="Telefone" value={selectedSupplier.phone} />
                <Detail label="Banco" value={selectedSupplier.bankName} />
                <Detail label="Agência" value={selectedSupplier.bankBranch} />
                <Detail label="Conta" value={selectedSupplier.bankAccount} />
                <Detail label="Chave PIX" value={selectedSupplier.pixKey} />
                <Detail
                  label="Forma de pagamento preferida"
                  value={selectedSupplier.preferredPaymentMethod}
                />
                <Detail
                  label="Prazo padrão (dias)"
                  value={
                    selectedSupplier.defaultPaymentTermDays === null
                      ? null
                      : String(selectedSupplier.defaultPaymentTermDays)
                  }
                />
                <Detail
                  label="Endereço"
                  value={[
                    [
                      selectedSupplier.street,
                      selectedSupplier.addressNumber,
                      selectedSupplier.complement,
                    ]
                      .filter(Boolean)
                      .join(", "),
                    [selectedSupplier.neighborhood, selectedSupplier.city, selectedSupplier.state]
                      .filter(Boolean)
                      .join(" - "),
                    selectedSupplier.cep ? `CEP: ${selectedSupplier.cep}` : "",
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                />
                <Detail label="Observações" value={selectedSupplier.notes} />
              </dl>
            </section>
          )}

          <section className="rounded-lg border border-zinc-200 bg-white shadow-sm">
            {isLoading ? (
              <div className="p-8 text-center text-sm text-zinc-500">
                Carregando fornecedores...
              </div>
            ) : loadError ? (
              <div role="alert" className="p-8 text-center text-sm text-red-600">
                {loadError}
              </div>
            ) : suppliers.length === 0 ? (
              <div className="p-8 text-center text-sm text-zinc-500">
                Nenhum fornecedor encontrado para os filtros selecionados.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-zinc-200 bg-zinc-50 text-xs font-semibold uppercase tracking-wide text-zinc-600">
                      <th className="px-4 py-3">Razão social</th>
                      <th className="px-4 py-3">CPF/CNPJ</th>
                      <th className="px-4 py-3">Contato</th>
                      <th className="px-4 py-3">Status</th>
                      <th className="px-4 py-3 text-right">Ações</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-zinc-200">
                    {suppliers.map((supplier) => (
                      <tr key={supplier.id} className="hover:bg-zinc-50">
                        <td className="px-4 py-3 font-medium text-zinc-900">
                          {supplier.legalName}
                          {supplier.tradeName && (
                            <span className="block text-xs font-normal text-zinc-500">
                              {supplier.tradeName}
                            </span>
                          )}
                        </td>
                        <td className="px-4 py-3 text-zinc-600">{supplier.taxDocument || "—"}</td>
                        <td className="px-4 py-3 text-zinc-600">
                          {supplier.email || supplier.phone || "—"}
                        </td>
                        <td className="px-4 py-3">
                          <span
                            className={`inline-block rounded-full px-2 py-0.5 text-xs font-medium ${
                              supplier.active
                                ? "bg-emerald-100 text-emerald-800"
                                : "bg-zinc-200 text-zinc-700"
                            }`}
                          >
                            {supplier.active ? "Ativo" : "Inativo"}
                          </span>
                        </td>
                        <td className="px-4 py-3 text-right">
                          <div className="flex justify-end gap-2">
                            <button
                              type="button"
                              onClick={() => handleView(supplier)}
                              className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                            >
                              Ver
                            </button>
                            <button
                              type="button"
                              onClick={() => openEditForm(supplier)}
                              className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-100"
                            >
                              Editar
                            </button>
                            {supplier.active && (
                              <button
                                type="button"
                                onClick={() => setSupplierToDeactivate(supplier)}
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
                      setPage((current) => Math.max(0, current - 1));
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
                      setPage((current) => current + 1);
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
            open={Boolean(supplierToDeactivate)}
            title="Desativar fornecedor"
            description={`Deseja desativar o fornecedor "${supplierToDeactivate?.legalName ?? ""}"? O histórico de despesas e contas a pagar será preservado.`}
            confirmLabel="Desativar fornecedor"
            tone="danger"
            isLoading={isDeactivating}
            onConfirm={handleConfirmDeactivate}
            onCancel={() => setSupplierToDeactivate(null)}
          />
        </main>
      )}
    </ProtectedRoute>
  );
}

function Detail({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <div>
      <dt className="text-xs font-medium text-zinc-500">{label}</dt>
      <dd className="whitespace-pre-wrap text-zinc-900">{value || "—"}</dd>
    </div>
  );
}
