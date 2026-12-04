"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormErrorSummary, TextField } from "@/components/form-controls";
import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { requiredField } from "@/lib/validation";
import { canManageMasterData } from "@/lib/permissions";
import {
  createInventoryMovement,
  createProduct,
  deactivateProduct,
  fetchInvoiceLines,
  fetchProductById,
  fetchInventoryMovements,
  fetchProducts,
  importInvoiceLines,
  InventoryMovement,
  InvoiceLineItem,
  Product,
  ProductKind,
  ProductRequest,
  updateProduct,
} from "@/lib/products";

type ProductFormData = Omit<ProductRequest, "kind"> & {
  kind: ProductKind;
};

const EMPTY_FORM: ProductFormData = {
  kind: "PRODUCT",
  code: "",
  description: "",
  ncm: "",
  cstCsosn: "",
  cfop: "",
  unit: "",
  quantity: "",
  unitPrice: "",
  totalPrice: "",
  discount: "",
  icmsBase: "",
  icmsValue: "",
  ipiValue: "",
  issqnBase: "",
  issqnValue: "",
};

const INPUT_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

const SUPPORTED_UNITS = [
  ["UN", "Unidade"],
  ["KG", "Quilograma"],
  ["G", "Grama"],
  ["L", "Litro"],
  ["ML", "Mililitro"],
  ["M", "Metro"],
  ["CM", "Centímetro"],
  ["HR", "Hora (HR)"],
  ["HOUR", "Hora"],
  ["DAY", "Dia"],
  ["MONTH", "Mês"],
  ["SERV", "Serviço"],
  ["KIT", "Kit"],
  ["BOX", "Caixa"],
  ["PACK", "Pacote"],
] as const;

function optionalValue(value: string | null | undefined): string | null {
  return value?.trim() ? value.trim() : null;
}

function decimalValue(value: string | null | undefined): string | null {
  return optionalValue(value);
}

function formatDecimal(value: string | null | undefined): string {
  return value ?? "—";
}

export default function ProductsPage() {
  const { token, account } = useAuth();
  const canManage = canManageMasterData(account);
  const [products, setProducts] = useState<Product[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [kindFilter, setKindFilter] = useState<"ALL" | ProductKind>("ALL");
  const [activeFilter, setActiveFilter] = useState<"ALL" | "ACTIVE" | "INACTIVE">("ACTIVE");
  const [sort, setSort] = useState("createdAt,desc");
  const [refreshTick, setRefreshTick] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState<Product | null>(null);
  const [formData, setFormData] = useState<ProductFormData>(EMPTY_FORM);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [productToDeactivate, setProductToDeactivate] = useState<Product | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);
  const [movementRows, setMovementRows] = useState<InventoryMovement[]>([]);
  const [movementProductId, setMovementProductId] = useState<string | null>(null);
  const [movementPage, setMovementPage] = useState(0);
  const [movementTotalPages, setMovementTotalPages] = useState(0);
  const [movementError, setMovementError] = useState<string | null>(null);
  const [movementQuantity, setMovementQuantity] = useState("");
  const [movementReason, setMovementReason] = useState("");
  const [isMovementLoading, setIsMovementLoading] = useState(false);

  const [invoiceLines, setInvoiceLines] = useState<InvoiceLineItem[]>([]);
  const [invoiceLineProductId, setInvoiceLineProductId] = useState<string | null>(null);
  const [invoiceLineError, setInvoiceLineError] = useState<string | null>(null);
  const [isImportOpen, setIsImportOpen] = useState(false);
  const [importLines, setImportLines] = useState<ProductFormData[]>([{ ...EMPTY_FORM }]);
  const [isImporting, setIsImporting] = useState(false);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setRefreshTick((current) => current + 1);
  }, []);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;
    const active = activeFilter === "ALL" ? undefined : activeFilter === "ACTIVE";

    fetchProducts(token, {
      search,
      kind: kindFilter === "ALL" ? undefined : kindFilter,
      active,
      page,
      size: 10,
      sort,
    })
      .then((result) => {
        if (cancelled) return;
        setProducts(result.content);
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
  }, [token, canManage, search, kindFilter, activeFilter, page, sort, refreshTick]);

  useEffect(() => {
    if (!token || !selectedProduct || selectedProduct.kind !== "PRODUCT") {
      return;
    }

    let cancelled = false;
    fetchInventoryMovements(token, selectedProduct.id, movementPage)
      .then((result) => {
        if (!cancelled) {
          setMovementRows(result.content);
          setMovementProductId(selectedProduct.id);
          setMovementTotalPages(result.totalPages);
          setMovementError(null);
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setMovementProductId(selectedProduct.id);
          setMovementError(extractAuthErrorMessage(error));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token, selectedProduct, movementPage, refreshTick]);

  useEffect(() => {
    if (!token || !selectedProduct) {
      return;
    }

    let cancelled = false;
    fetchInvoiceLines(token, selectedProduct.id, 0, 20)
      .then((result) => {
        if (!cancelled) {
          setInvoiceLines(result.content);
          setInvoiceLineProductId(selectedProduct.id);
          setInvoiceLineError(null);
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setInvoiceLineProductId(selectedProduct.id);
          setInvoiceLineError(extractAuthErrorMessage(error));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token, selectedProduct, refreshTick]);

  const openCreateForm = () => {
    setEditingProduct(null);
    setFormData(EMPTY_FORM);
    setFormError(null);
    setIsFormOpen(true);
  };

  const openEditForm = (product: Product) => {
    setEditingProduct(product);
    setFormData({
      kind: product.kind,
      code: product.code ?? "",
      description: product.description,
      ncm: product.ncm ?? "",
      cstCsosn: product.cstCsosn ?? "",
      cfop: product.cfop ?? "",
      unit: product.unit ?? "",
      quantity: "",
      unitPrice: product.unitPrice ?? "",
      totalPrice: product.totalPrice ?? "",
      discount: product.discount ?? "",
      icmsBase: product.icmsBase ?? "",
      icmsValue: product.icmsValue ?? "",
      ipiValue: product.ipiValue ?? "",
      issqnBase: product.issqnBase ?? "",
      issqnValue: product.issqnValue ?? "",
    });
    setFormError(null);
    setIsFormOpen(true);
  };

  const handleKindChange = (kind: ProductKind) => {
    setFormData((current) => ({
      ...current,
      kind,
      quantity: kind === "PRODUCT" ? current.quantity : "",
      ncm: kind === "PRODUCT" ? current.ncm : "",
      cstCsosn: kind === "PRODUCT" ? current.cstCsosn : "",
      cfop: kind === "PRODUCT" ? current.cfop : "",
      icmsBase: kind === "PRODUCT" ? current.icmsBase : "",
      icmsValue: kind === "PRODUCT" ? current.icmsValue : "",
      ipiValue: kind === "PRODUCT" ? current.ipiValue : "",
      issqnBase: kind === "SERVICE" ? current.issqnBase : "",
      issqnValue: kind === "SERVICE" ? current.issqnValue : "",
    }));
  };

  const handleSave = async (event: React.FormEvent) => {
    event.preventDefault();
    const validationError = requiredField(formData.description, "Descrição");
    if (!token || validationError) {
      setFormError(validationError ?? "Sessão expirada. Entre novamente.");
      toast.error(validationError ?? "Sessão expirada. Entre novamente.");
      return;
    }

    const request: ProductRequest = {
      kind: formData.kind,
      code: optionalValue(formData.code),
      description: formData.description,
      unit: optionalValue(formData.unit),
      unitPrice: decimalValue(formData.unitPrice),
      totalPrice: decimalValue(formData.totalPrice),
      discount: decimalValue(formData.discount),
      ...(formData.kind === "PRODUCT"
        ? {
            ncm: optionalValue(formData.ncm),
            cstCsosn: optionalValue(formData.cstCsosn),
            cfop: optionalValue(formData.cfop),
            quantity: editingProduct ? undefined : decimalValue(formData.quantity),
            icmsBase: decimalValue(formData.icmsBase),
            icmsValue: decimalValue(formData.icmsValue),
            ipiValue: decimalValue(formData.ipiValue),
          }
        : {
            issqnBase: decimalValue(formData.issqnBase),
            issqnValue: decimalValue(formData.issqnValue),
          }),
    };

    setIsSubmitting(true);
    try {
      const saved = editingProduct
        ? await updateProduct(token, editingProduct.id, request)
        : await createProduct(token, request);
      setSelectedProduct(saved);
      setIsFormOpen(false);
      triggerReload();
      toast.success(editingProduct ? "Item atualizado." : "Item cadastrado.");
    } catch (error: unknown) {
      const message = extractAuthErrorMessage(error);
      setFormError(message);
      toast.error(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!token || !productToDeactivate) return;
    setIsDeactivating(true);
    try {
      const saved = await deactivateProduct(token, productToDeactivate.id);
      setSelectedProduct(saved);
      setProductToDeactivate(null);
      triggerReload();
      toast.success("Item desativado.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsDeactivating(false);
    }
  };

  const handleMovement = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !selectedProduct) return;
    if (!movementQuantity.trim() || !movementReason.trim()) {
      toast.error("Informe a quantidade e o motivo da movimentação.");
      return;
    }
    setIsMovementLoading(true);
    try {
      await createInventoryMovement(
        token,
        selectedProduct.id,
        movementQuantity.trim(),
        movementReason.trim(),
      );
      setSelectedProduct(await fetchProductById(token, selectedProduct.id));
      setMovementQuantity("");
      setMovementReason("");
      triggerReload();
      toast.success("Movimentação registrada.");
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsMovementLoading(false);
    }
  };

  const openImportForm = () => {
    setImportLines([{ ...EMPTY_FORM }]);
    setIsImportOpen(true);
  };

  const updateImportLine = (index: number, patch: Partial<ProductFormData>) => {
    setImportLines((current) =>
      current.map((line, i) => (i === index ? { ...line, ...patch } : line)),
    );
  };

  const handleImportKindChange = (index: number, kind: ProductKind) => {
    setImportLines((current) =>
      current.map((line, i) =>
        i === index
          ? {
              ...line,
              kind,
              ncm: kind === "PRODUCT" ? line.ncm : "",
              cstCsosn: kind === "PRODUCT" ? line.cstCsosn : "",
              cfop: kind === "PRODUCT" ? line.cfop : "",
              icmsBase: kind === "PRODUCT" ? line.icmsBase : "",
              icmsValue: kind === "PRODUCT" ? line.icmsValue : "",
              ipiValue: kind === "PRODUCT" ? line.ipiValue : "",
              issqnBase: kind === "SERVICE" ? line.issqnBase : "",
              issqnValue: kind === "SERVICE" ? line.issqnValue : "",
            }
          : line,
      ),
    );
  };

  const handleBatchImport = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || importLines.length === 0) return;
    if (importLines.some((line) => !line.description.trim())) {
      toast.error("A descrição é obrigatória em todos os itens da nota.");
      return;
    }

    const items: ProductRequest[] = importLines.map((line) => ({
      kind: line.kind,
      code: optionalValue(line.code),
      description: line.description,
      unit: optionalValue(line.unit),
      quantity: decimalValue(line.quantity),
      unitPrice: decimalValue(line.unitPrice),
      totalPrice: decimalValue(line.totalPrice),
      discount: decimalValue(line.discount),
      ...(line.kind === "PRODUCT"
        ? {
            ncm: optionalValue(line.ncm),
            cstCsosn: optionalValue(line.cstCsosn),
            cfop: optionalValue(line.cfop),
            icmsBase: decimalValue(line.icmsBase),
            icmsValue: decimalValue(line.icmsValue),
            ipiValue: decimalValue(line.ipiValue),
          }
        : {
            issqnBase: decimalValue(line.issqnBase),
            issqnValue: decimalValue(line.issqnValue),
          }),
    }));

    setIsImporting(true);
    try {
      const imported = await importInvoiceLines(token, items);
      setIsImportOpen(false);
      triggerReload();
      toast.success(
        `${imported.length} ${imported.length === 1 ? "item importado" : "itens importados"} da nota fiscal.`,
      );
    } catch (error: unknown) {
      toast.error(extractAuthErrorMessage(error));
    } finally {
      setIsImporting(false);
    }
  };

  if (!canManage) {
    return (
      <ProtectedRoute>
        <main id="main-content" className="mx-auto w-full max-w-6xl px-6 py-10">
          <p className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            Você não tem permissão para gerenciar produtos e serviços.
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
              Produtos e serviços
            </h1>
          </div>
          <UserNav />
        </header>

        <section className="rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-lg font-semibold text-zinc-900">Catálogo</h2>
              <p className="text-sm text-zinc-600">
                {totalElements} {totalElements === 1 ? "item cadastrado" : "itens cadastrados"}
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={openImportForm}
                className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
              >
                Importar itens de nota
              </button>
              <button
                type="button"
                onClick={openCreateForm}
                className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800"
              >
                Novo item
              </button>
            </div>
          </div>

          <div className="mb-4 grid gap-3 md:grid-cols-5">
            <label className="text-sm text-zinc-700 md:col-span-2">
              Buscar
              <input
                className={INPUT_CLASS}
                value={search}
                onChange={(event) => {
                  setPage(0);
                  setSearch(event.target.value);
                }}
                placeholder="Código ou descrição"
              />
            </label>
            <label className="text-sm text-zinc-700">
              Tipo
              <select
                className={INPUT_CLASS}
                value={kindFilter}
                onChange={(event) => {
                  setPage(0);
                  setKindFilter(event.target.value as "ALL" | ProductKind);
                }}
              >
                <option value="ALL">Todos</option>
                <option value="PRODUCT">Produto</option>
                <option value="SERVICE">Serviço</option>
              </select>
            </label>
            <label className="text-sm text-zinc-700">
              Situação
              <select
                className={INPUT_CLASS}
                value={activeFilter}
                onChange={(event) => {
                  setPage(0);
                  setActiveFilter(event.target.value as "ALL" | "ACTIVE" | "INACTIVE");
                }}
              >
                <option value="ACTIVE">Ativos</option>
                <option value="INACTIVE">Inativos</option>
                <option value="ALL">Todos</option>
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
                <option value="description,asc">Descrição (A–Z)</option>
                <option value="code,asc">Código (A–Z)</option>
                <option value="kind,asc">Tipo</option>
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
            <p className="py-10 text-center text-sm text-zinc-500">Carregando catálogo...</p>
          ) : !loadError && products.length === 0 ? (
            <div className="rounded-md border border-dashed border-zinc-300 px-4 py-10 text-center">
              <p className="font-medium text-zinc-800">Nenhum item encontrado</p>
              <p className="mt-1 text-sm text-zinc-500">
                Ajuste os filtros ou cadastre um produto ou serviço.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[680px] text-left text-sm">
                <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-3 py-3">Item</th>
                    <th className="px-3 py-3">Tipo</th>
                    <th className="px-3 py-3">Estoque</th>
                    <th className="px-3 py-3">Preço unitário</th>
                    <th className="px-3 py-3">Situação</th>
                    <th className="px-3 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {products.map((product) => (
                    <tr key={product.id} className="hover:bg-zinc-50">
                      <td className="px-3 py-3">
                        <button
                          type="button"
                          onClick={() => {
                            setMovementPage(0);
                            setSelectedProduct(product);
                          }}
                          className="text-left font-medium text-zinc-900 hover:underline"
                        >
                          {product.description}
                        </button>
                        <p className="mt-0.5 text-xs text-zinc-500">{product.code || "Sem código"}</p>
                      </td>
                      <td className="px-3 py-3">
                        {product.kind === "PRODUCT" ? "Produto" : "Serviço"}
                      </td>
                      <td className="px-3 py-3">
                        {product.kind === "PRODUCT" ? formatDecimal(product.quantity) : "—"}
                      </td>
                      <td className="px-3 py-3">{formatDecimal(product.unitPrice)}</td>
                      <td className="px-3 py-3">
                        <span
                          className={`rounded-full px-2 py-1 text-xs ${
                            product.active
                              ? "bg-emerald-50 text-emerald-700"
                              : "bg-zinc-100 text-zinc-600"
                          }`}
                        >
                          {product.active ? "Ativo" : "Inativo"}
                        </span>
                      </td>
                      <td className="px-3 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => openEditForm(product)}
                          className="mr-3 font-medium text-zinc-700 underline"
                        >
                          Editar
                        </button>
                        {product.active && (
                          <button
                            type="button"
                            onClick={() => setProductToDeactivate(product)}
                            className="font-medium text-red-700 underline"
                          >
                            Desativar
                          </button>
                        )}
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

        {selectedProduct && (
          <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-5 shadow-sm">
            <div className="mb-4 flex items-start justify-between gap-4">
              <div>
                <p className="text-xs font-medium uppercase text-zinc-500">Detalhes do item</p>
                <h2 className="mt-1 text-xl font-semibold text-zinc-900">
                  {selectedProduct.description}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setSelectedProduct(null)}
                className="rounded border border-zinc-300 px-3 py-1.5 text-sm text-zinc-700"
              >
                Fechar
              </button>
            </div>
            <dl className="grid gap-3 text-sm sm:grid-cols-2 lg:grid-cols-4">
              <Detail label="Tipo" value={selectedProduct.kind === "PRODUCT" ? "Produto" : "Serviço"} />
              <Detail label="Código" value={selectedProduct.code} />
              <Detail label="Unidade" value={selectedProduct.unit} />
              <Detail label="Preço unitário" value={selectedProduct.unitPrice} />
              <Detail label="NCM" value={selectedProduct.ncm} />
              <Detail label="CST/CSOSN" value={selectedProduct.cstCsosn} />
              <Detail label="CFOP" value={selectedProduct.cfop} />
              <Detail label="Desconto" value={selectedProduct.discount} />
              <Detail label="ICMS base / valor" value={`${formatDecimal(selectedProduct.icmsBase)} / ${formatDecimal(selectedProduct.icmsValue)}`} />
              <Detail label="IPI" value={selectedProduct.ipiValue} />
              <Detail label="ISSQN base / valor" value={`${formatDecimal(selectedProduct.issqnBase)} / ${formatDecimal(selectedProduct.issqnValue)}`} />
              <Detail label="Preço total padrão" value={selectedProduct.totalPrice} />
            </dl>

            {selectedProduct.kind === "PRODUCT" && (
              <div className="mt-6 border-t border-zinc-200 pt-5">
                <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
                  <div>
                    <h3 className="font-semibold text-zinc-900">Estoque e movimentações</h3>
                    <p className="text-sm text-zinc-600">
                      Saldo atual: {formatDecimal(selectedProduct.quantity)} {selectedProduct.unit ?? ""}
                    </p>
                  </div>
                </div>
                <form onSubmit={handleMovement} className="mb-4 grid gap-3 sm:grid-cols-[1fr_2fr_auto]">
                  <label className="text-sm text-zinc-700">
                    Variação (positiva ou negativa)
                    <input
                      className={INPUT_CLASS}
                      type="text"
                      inputMode="decimal"
                      value={movementQuantity}
                      onChange={(event) => setMovementQuantity(event.target.value)}
                      placeholder="Ex.: 2.0000 ou -1"
                      required
                    />
                  </label>
                  <label className="text-sm text-zinc-700">
                    Motivo
                    <input
                      className={INPUT_CLASS}
                      value={movementReason}
                      onChange={(event) => setMovementReason(event.target.value)}
                      maxLength={500}
                      required
                    />
                  </label>
                  <button
                    type="submit"
                    disabled={isMovementLoading}
                    className="self-end rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-50"
                  >
                    {isMovementLoading ? "Salvando..." : "Registrar"}
                  </button>
                </form>
                {movementProductId !== selectedProduct.id ? (
                  <p className="text-sm text-zinc-500">Carregando movimentações...</p>
                ) : movementError ? (
                  <p role="alert" className="mb-3 text-sm text-red-700">
                    {movementError}
                  </p>
                ) : movementRows.length === 0 ? (
                  <p className="text-sm text-zinc-500">Nenhuma movimentação registrada.</p>
                ) : (
                  <ul className="divide-y divide-zinc-100">
                    {movementRows.map((movement) => (
                      <li
                        key={movement.id}
                        className="flex flex-wrap justify-between gap-2 py-2 text-sm"
                      >
                        <span>{movement.reason}</span>
                        <span className="text-zinc-600">
                          {movement.quantityDelta} ·{" "}
                          {new Date(movement.occurredAt).toLocaleString("pt-BR")}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
                {movementTotalPages > 1 && (
                  <div className="mt-3 flex items-center justify-between border-t border-zinc-200 pt-3 text-sm">
                    <span className="text-zinc-600">
                      Página {movementPage + 1} de {movementTotalPages}
                    </span>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={movementPage === 0}
                        onClick={() => setMovementPage((current) => current - 1)}
                        className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                      >
                        Anterior
                      </button>
                      <button
                        type="button"
                        disabled={movementPage + 1 >= movementTotalPages}
                        onClick={() => setMovementPage((current) => current + 1)}
                        className="rounded border border-zinc-300 px-3 py-1.5 disabled:opacity-40"
                      >
                        Próxima
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}

            <div className="mt-6 border-t border-zinc-200 pt-5">
              <h3 className="font-semibold text-zinc-900">Linhas de nota fiscal importadas</h3>
              <p className="mb-3 text-sm text-zinc-600">
                Histórico de linhas extraídas para este item (incluindo quantidade de serviço e
                descrição original preservada).
              </p>
              {invoiceLineProductId !== selectedProduct.id ? (
                <p className="text-sm text-zinc-500">Carregando linhas de nota fiscal...</p>
              ) : invoiceLineError ? (
                <p role="alert" className="mb-3 text-sm text-red-700">
                  {invoiceLineError}
                </p>
              ) : invoiceLines.length === 0 ? (
                <p className="text-sm text-zinc-500">
                  Nenhuma linha de nota fiscal vinculada a este item.
                </p>
              ) : (
                <ul className="divide-y divide-zinc-100">
                  {invoiceLines.map((line) => (
                    <li
                      key={line.id}
                      className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm"
                    >
                      <div>
                        <p className="whitespace-pre-wrap font-medium text-zinc-900">
                          {line.description}
                        </p>
                        <p className="text-xs text-zinc-500">
                          Qtd.: {formatDecimal(line.quantity)} {line.unit ?? ""} · Unit.:{" "}
                          {formatDecimal(line.unitPrice)} · Total: {formatDecimal(line.totalPrice)}
                        </p>
                      </div>
                      <span className="text-xs text-zinc-500">
                        {new Date(line.importedAt).toLocaleString("pt-BR")}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        )}

        {isImportOpen && (
          <div className="fixed inset-0 z-50 overflow-y-auto bg-black/40 p-4">
            <form
              onSubmit={handleBatchImport}
              className="mx-auto my-6 max-w-4xl rounded-lg bg-white p-6 shadow-xl"
            >
              <div className="mb-5 flex items-start justify-between gap-4">
                <div>
                  <h2 className="text-xl font-semibold text-zinc-900">
                    Importar linhas de nota fiscal
                  </h2>
                  <p className="mt-1 text-sm text-zinc-600">
                    Extraia produtos e serviços como linhas separadas, incluindo quantidade de
                    serviço e preservando a descrição original da nota.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setIsImportOpen(false)}
                  className="text-sm text-zinc-600 underline"
                >
                  Cancelar
                </button>
              </div>

              <div className="space-y-6">
                {importLines.map((line, index) => (
                  <div
                    key={index}
                    className="rounded-md border border-zinc-200 bg-zinc-50 p-4"
                  >
                    <div className="mb-3 flex items-center justify-between">
                      <span className="text-sm font-semibold text-zinc-800">
                        Linha #{index + 1}
                      </span>
                      {importLines.length > 1 && (
                        <button
                          type="button"
                          onClick={() =>
                            setImportLines((current) =>
                              current.filter((_, itemIndex) => itemIndex !== index),
                            )
                          }
                          className="text-xs font-medium text-red-700 underline"
                        >
                          Remover linha
                        </button>
                      )}
                    </div>
                    <div className="grid gap-3 sm:grid-cols-3">
                      <label className="text-sm text-zinc-700">
                        Tipo
                        <select
                          className={INPUT_CLASS}
                          value={line.kind}
                          onChange={(event) =>
                            handleImportKindChange(index, event.target.value as ProductKind)
                          }
                        >
                          <option value="PRODUCT">Produto físico</option>
                          <option value="SERVICE">Serviço</option>
                        </select>
                      </label>
                      <label className="text-sm text-zinc-700">
                        Código
                        <input
                          className={INPUT_CLASS}
                          value={line.code ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { code: event.target.value })
                          }
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Unidade
                        <input
                          className={INPUT_CLASS}
                          value={line.unit ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { unit: event.target.value })
                          }
                        />
                      </label>
                      <label className="text-sm text-zinc-700 sm:col-span-3">
                        Descrição original da nota *
                        <textarea
                          className={INPUT_CLASS}
                          rows={2}
                          maxLength={2000}
                          value={line.description}
                          onChange={(event) =>
                            updateImportLine(index, { description: event.target.value })
                          }
                          required
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Quantidade ({line.kind === "SERVICE" ? "serviço" : "estoque inicial"})
                        <input
                          className={INPUT_CLASS}
                          inputMode="decimal"
                          value={line.quantity ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { quantity: event.target.value })
                          }
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Preço unitário
                        <input
                          className={INPUT_CLASS}
                          inputMode="decimal"
                          value={line.unitPrice ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { unitPrice: event.target.value })
                          }
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Preço total
                        <input
                          className={INPUT_CLASS}
                          inputMode="decimal"
                          value={line.totalPrice ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { totalPrice: event.target.value })
                          }
                        />
                      </label>
                      <label className="text-sm text-zinc-700">
                        Desconto
                        <input
                          className={INPUT_CLASS}
                          inputMode="decimal"
                          value={line.discount ?? ""}
                          onChange={(event) =>
                            updateImportLine(index, { discount: event.target.value })
                          }
                        />
                      </label>
                      {line.kind === "PRODUCT" ? (
                        <>
                          <label className="text-sm text-zinc-700">
                            NCM
                            <input
                              className={INPUT_CLASS}
                              value={line.ncm ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { ncm: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            CST/CSOSN
                            <input
                              className={INPUT_CLASS}
                              value={line.cstCsosn ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { cstCsosn: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            CFOP
                            <input
                              className={INPUT_CLASS}
                              value={line.cfop ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { cfop: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            Base ICMS
                            <input
                              className={INPUT_CLASS}
                              inputMode="decimal"
                              value={line.icmsBase ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { icmsBase: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            Valor ICMS
                            <input
                              className={INPUT_CLASS}
                              inputMode="decimal"
                              value={line.icmsValue ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { icmsValue: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            Valor IPI
                            <input
                              className={INPUT_CLASS}
                              inputMode="decimal"
                              value={line.ipiValue ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { ipiValue: event.target.value })
                              }
                            />
                          </label>
                        </>
                      ) : (
                        <>
                          <label className="text-sm text-zinc-700">
                            Base ISSQN
                            <input
                              className={INPUT_CLASS}
                              inputMode="decimal"
                              value={line.issqnBase ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { issqnBase: event.target.value })
                              }
                            />
                          </label>
                          <label className="text-sm text-zinc-700">
                            Valor ISSQN
                            <input
                              className={INPUT_CLASS}
                              inputMode="decimal"
                              value={line.issqnValue ?? ""}
                              onChange={(event) =>
                                updateImportLine(index, { issqnValue: event.target.value })
                              }
                            />
                          </label>
                        </>
                      )}
                    </div>
                  </div>
                ))}
              </div>

              <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-zinc-200 pt-4">
                <button
                  type="button"
                  onClick={() =>
                    setImportLines((current) => [...current, { ...EMPTY_FORM }])
                  }
                  className="rounded-md border border-zinc-300 px-3 py-1.5 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                >
                  + Adicionar linha
                </button>
                <div className="flex gap-3">
                  <button
                    type="button"
                    onClick={() => setIsImportOpen(false)}
                    className="rounded-md border border-zinc-300 px-4 py-2 text-sm text-zinc-700"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={isImporting}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-50"
                  >
                    {isImporting ? "Importando..." : "Importar linhas"}
                  </button>
                </div>
              </div>
            </form>
          </div>
        )}

        {isFormOpen && (
          <div className="fixed inset-0 z-50 overflow-y-auto bg-black/40 p-4">
            <FormErrorSummary message={formError} />
            <form
              onSubmit={handleSave}
              className="mx-auto my-6 max-w-3xl rounded-lg bg-white p-6 shadow-xl"
            >
              <div className="mb-5 flex items-start justify-between gap-4">
                <div>
                  <h2 className="text-xl font-semibold text-zinc-900">
                    {editingProduct ? "Editar item" : "Cadastrar item"}
                  </h2>
                  <p className="mt-1 text-sm text-zinc-600">
                    Descrições são armazenadas exatamente como informadas.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setIsFormOpen(false)}
                  className="text-sm text-zinc-600 underline"
                >
                  Cancelar
                </button>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <label className="text-sm text-zinc-700">
                  Tipo
                  <select
                    className={INPUT_CLASS}
                    value={formData.kind}
                    onChange={(event) => handleKindChange(event.target.value as ProductKind)}
                    disabled={Boolean(editingProduct)}
                  >
                    <option value="PRODUCT">Produto físico</option>
                    <option value="SERVICE">Serviço</option>
                  </select>
                </label>
                <Field label="Código" name="code" value={formData.code} onChange={setFormData} />
                <label className="text-sm text-zinc-700 sm:col-span-2">
                  Descrição
                  <textarea
                    className={INPUT_CLASS}
                    rows={2}
                    maxLength={2000}
                    value={formData.description}
                    onChange={(event) =>
                      setFormData((current) => ({ ...current, description: event.target.value }))
                    }
                    required
                  />
                </label>
                <label className="text-sm text-zinc-700">
                  Unidade
                  <select
                    className={INPUT_CLASS}
                    value={formData.unit ?? ""}
                    onChange={(event) =>
                      setFormData((current) => ({ ...current, unit: event.target.value }))
                    }
                  >
                    <option value="">Selecione uma unidade</option>
                    {SUPPORTED_UNITS.map(([value, label]) => (
                      <option key={value} value={value}>
                        {label} ({value})
                      </option>
                    ))}
                  </select>
                </label>
                {!editingProduct && formData.kind === "PRODUCT" && (
                  <Field
                    label="Estoque inicial"
                    name="quantity"
                    value={formData.quantity}
                    onChange={setFormData}
                    decimal
                  />
                )}
                <Field
                  label="Preço unitário padrão"
                  name="unitPrice"
                  value={formData.unitPrice}
                  onChange={setFormData}
                  decimal
                />
                <Field
                  label="Preço total padrão"
                  name="totalPrice"
                  value={formData.totalPrice}
                  onChange={setFormData}
                  decimal
                />
                <Field
                  label="Desconto padrão"
                  name="discount"
                  value={formData.discount}
                  onChange={setFormData}
                  decimal
                />
                {formData.kind === "PRODUCT" ? (
                  <>
                    <Field label="NCM" name="ncm" value={formData.ncm} onChange={setFormData} />
                    <Field
                      label="CST/CSOSN"
                      name="cstCsosn"
                      value={formData.cstCsosn}
                      onChange={setFormData}
                    />
                    <Field label="CFOP" name="cfop" value={formData.cfop} onChange={setFormData} />
                    <Field
                      label="Base ICMS"
                      name="icmsBase"
                      value={formData.icmsBase}
                      onChange={setFormData}
                      decimal
                    />
                    <Field
                      label="Valor ICMS"
                      name="icmsValue"
                      value={formData.icmsValue}
                      onChange={setFormData}
                      decimal
                    />
                    <Field
                      label="Valor IPI"
                      name="ipiValue"
                      value={formData.ipiValue}
                      onChange={setFormData}
                      decimal
                    />
                  </>
                ) : (
                  <>
                    <Field
                      label="Base ISSQN"
                      name="issqnBase"
                      value={formData.issqnBase}
                      onChange={setFormData}
                      decimal
                    />
                    <Field
                      label="Valor ISSQN"
                      name="issqnValue"
                      value={formData.issqnValue}
                      onChange={setFormData}
                      decimal
                    />
                  </>
                )}
              </div>
              <div className="mt-6 flex justify-end gap-3 border-t border-zinc-200 pt-4">
                <button
                  type="button"
                  onClick={() => setIsFormOpen(false)}
                  className="rounded-md border border-zinc-300 px-4 py-2 text-sm text-zinc-700"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting}
                  className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-50"
                >
                  {isSubmitting ? "Salvando..." : "Salvar item"}
                </button>
              </div>
            </form>
          </div>
        )}

        <ConfirmDialog
          open={Boolean(productToDeactivate)}
          title="Desativar produto ou serviço"
          description={`Deseja desativar "${productToDeactivate?.description ?? ""}"? O histórico de estoque e vendas será preservado.`}
          confirmLabel="Desativar item"
          tone="danger"
          isLoading={isDeactivating}
          onConfirm={handleConfirmDeactivate}
          onCancel={() => setProductToDeactivate(null)}
        />
      </main>
    </ProtectedRoute>
  );
}

function Field<K extends keyof ProductFormData>({
  label,
  name,
  value,
  onChange,
  decimal = false,
}: {
  label: string;
  name: K;
  value: ProductFormData[K];
  onChange: React.Dispatch<React.SetStateAction<ProductFormData>>;
  decimal?: boolean;
}) {
  return (
    <TextField
      label={label}
      value={value ?? ""}
      inputMode={decimal ? "decimal" : "text"}
      onChange={(nextValue) => onChange((current) => ({ ...current, [name]: nextValue }))}
    />
  );
}

function Detail({ label, value }: { label: string; value: string | null }) {
  return (
    <div>
      <dt className="text-xs text-zinc-500">{label}</dt>
      <dd className="mt-0.5 break-words font-medium text-zinc-900">{value || "—"}</dd>
    </div>
  );
}
