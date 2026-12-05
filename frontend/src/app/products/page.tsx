"use client";

import { useEffect, useState } from "react";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { canManageMasterData } from "@/lib/permissions";
import { createProduct, deactivateProduct, fetchProducts, Product, ProductRequest, updateProduct } from "@/lib/products";

const inputClass = "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";

export default function ProductsPage() {
  const { token, account } = useAuth();
  const canManage = canManageMasterData(account);
  const [products, setProducts] = useState<Product[]>([]);
  const [search, setSearch] = useState("");
  const [refresh, setRefresh] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState<Product | null>(null);
  const [name, setName] = useState("");
  const [quantity, setQuantity] = useState("0");
  const [price, setPrice] = useState("");
  const [saving, setSaving] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState<Product | null>(null);

  useEffect(() => {
    if (!token || !canManage) return;
    let cancelled = false;
    fetchProducts(token, { search, active: true, size: 100, sort: "name,asc" })
      .then((result) => {
        if (!cancelled) {
          setProducts(result.content);
          setError(null);
        }
      })
      .catch((reason: unknown) => {
        if (!cancelled) {
          setError(extractAuthErrorMessage(reason));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token, canManage, search, refresh]);

  const resetForm = () => { setEditing(null); setName(""); setQuantity("0"); setPrice(""); };
  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!token || !name.trim() || !quantity || !price) return;
    const payload: ProductRequest = { name: name.trim(), quantity, price };
    setSaving(true);
    try {
      if (editing) await updateProduct(token, editing.id, payload);
      else await createProduct(token, payload);
      toast.success(editing ? "Produto atualizado." : "Produto cadastrado.");
      resetForm(); setRefresh((value) => value + 1);
    } catch (reason) { toast.error(extractAuthErrorMessage(reason)); }
    finally { setSaving(false); }
  };
  const edit = (product: Product) => {
    setEditing(product); setName(product.name); setQuantity(product.quantity); setPrice(product.price);
  };
  const deactivate = async () => {
    if (!token || !deactivateTarget) return;
    try { await deactivateProduct(token, deactivateTarget.id); setDeactivateTarget(null); setRefresh((value) => value + 1); toast.success("Produto desativado."); }
    catch (reason) { toast.error(extractAuthErrorMessage(reason)); }
  };

  return <ProtectedRoute><main className="mx-auto max-w-6xl space-y-6 p-4 sm:p-6">
    <header><h1 className="text-2xl font-semibold text-zinc-900">Produtos</h1><p className="mt-1 text-sm text-zinc-600">Gerencie seus produtos e o estoque disponível.</p></header>
    {canManage && <form onSubmit={submit} className="grid gap-4 rounded-lg border border-zinc-200 bg-white p-4 sm:grid-cols-4 sm:items-end">
      <label className="text-sm font-medium text-zinc-700">Nome<input className={inputClass} required maxLength={200} value={name} onChange={(event) => setName(event.target.value)} /></label>
      <label className="text-sm font-medium text-zinc-700">Quantidade<input className={inputClass} required type="number" min="0" step="0.0001" value={quantity} onChange={(event) => setQuantity(event.target.value)} /></label>
      <label className="text-sm font-medium text-zinc-700">Preço<input className={inputClass} required type="number" min="0" step="0.0001" value={price} onChange={(event) => setPrice(event.target.value)} /></label>
      <div className="flex gap-2"><button disabled={saving} className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-50">{saving ? "Salvando…" : editing ? "Salvar" : "Adicionar"}</button>{editing && <button type="button" onClick={resetForm} className="rounded-md border px-4 py-2 text-sm">Cancelar</button>}</div>
    </form>}
    <label className="block max-w-md text-sm font-medium text-zinc-700">Buscar por nome<input className={inputClass} value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Nome do produto" /></label>
    {error && <p role="alert" className="rounded-md bg-red-50 p-3 text-sm text-red-700">{error}</p>}
    <div className="overflow-x-auto rounded-lg border border-zinc-200 bg-white"><table className="w-full min-w-[520px] text-left text-sm"><thead className="bg-zinc-50 text-zinc-600"><tr><th className="px-4 py-3">Nome</th><th className="px-4 py-3">Quantidade</th><th className="px-4 py-3">Preço</th>{canManage && <th className="px-4 py-3">Ações</th>}</tr></thead>
      <tbody className="divide-y divide-zinc-100">{products.map((product) => <tr key={product.id}><td className="px-4 py-3 font-medium text-zinc-900">{product.name}</td><td className="px-4 py-3">{product.quantity}</td><td className="px-4 py-3">{product.price}</td>{canManage && <td className="flex gap-3 px-4 py-3"><button onClick={() => edit(product)} className="text-blue-700 hover:underline">Editar</button><button onClick={() => setDeactivateTarget(product)} className="text-red-700 hover:underline">Desativar</button></td>}</tr>)}{products.length === 0 && <tr><td colSpan={canManage ? 4 : 3} className="px-4 py-8 text-center text-zinc-500">Nenhum produto encontrado.</td></tr>}</tbody></table></div>
    <ConfirmDialog open={Boolean(deactivateTarget)} title="Desativar produto" description={`Deseja desativar ${deactivateTarget?.name ?? "este produto"}?`} confirmLabel="Desativar" onConfirm={deactivate} onCancel={() => setDeactivateTarget(null)} />
  </main></ProtectedRoute>;
}
