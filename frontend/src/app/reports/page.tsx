"use client";

import { useState } from "react";
import { toast } from "react-toastify";
import { ProtectedRoute } from "@/components/protected-route";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { authorizedFetch, getApiBaseUrl } from "@/lib/api";

const REPORTS = [
  ["RECEIVABLES", "Contas a receber"], ["PAYABLES", "Contas a pagar"],
  ["INCOME_EXPENSE", "Receitas e despesas"], ["CASH_FLOW", "Fluxo de caixa"],
  ["SALES", "Vendas"], ["CUSTOMERS_SUPPLIERS", "Clientes e fornecedores"],
] as const;

export default function ReportsPage() {
  const { token, account } = useAuth();
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const canManage = account?.accountType === "COMPANY";
  const download = async (type: string, format: string) => {
    if (!token) return;
    if (from && to && from > to) {
      toast.error("A data inicial não pode ser maior que a data final.");
      return;
    }
    const params = new URLSearchParams({ type, format });
    if (from) params.set("from", from);
    if (to) params.set("to", to);
    try {
      const response = await authorizedFetch(`${getApiBaseUrl()}/reports/export?${params.toString()}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!response.ok) {
        let message = `Falha ao exportar relatório (HTTP ${response.status}).`;
        try {
          const payload = (await response.json()) as { message?: string };
          if (payload?.message) message = payload.message;
        } catch {
          // ignore non-JSON error
        }
        toast.error(message);
        return;
      }
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `${type.toLowerCase()}-report.${format}`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (error) {
      toast.error(extractAuthErrorMessage(error));
    }
  };
  return <ProtectedRoute><main id="main-content" className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-6 px-4 py-8 sm:px-6 lg:px-8"><header className="flex items-end justify-between border-b border-zinc-200 pb-6"><div><p className="text-sm font-medium uppercase tracking-wide text-zinc-500">Visão financeira</p><h1 className="mt-1 text-3xl font-semibold">Relatórios e exportações</h1><p className="mt-2 text-sm text-zinc-600">Os arquivos incluem uma linha de total calculada sobre os mesmos filtros aplicados.</p></div></header>{!canManage ? <div className="rounded-xl border border-amber-200 bg-amber-50 p-5 text-sm text-amber-900">Relatórios financeiros estão disponíveis somente para contas de empresa.</div> : <><section className="grid gap-3 rounded-xl border border-zinc-200 bg-white p-4 sm:grid-cols-2"><label className="text-sm font-medium text-zinc-700">De<input type="date" value={from} onChange={(event) => setFrom(event.target.value)} className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2" /></label><label className="text-sm font-medium text-zinc-700">Até<input type="date" value={to} onChange={(event) => setTo(event.target.value)} className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2" /></label></section><div className="grid gap-4 md:grid-cols-2">{REPORTS.map(([type, label]) => <section key={type} className="rounded-xl border border-zinc-200 bg-white p-5"><h2 className="font-semibold">{label}</h2><div className="mt-4 flex flex-wrap gap-2">{(["pdf", "xlsx", "csv"] as const).map((format) => <button key={format} onClick={() => download(type, format)} className="rounded-md border border-zinc-300 px-3 py-2 text-sm font-medium hover:bg-zinc-50">Baixar {format.toUpperCase()}</button>)}</div></section>)}</div></>}</main></ProtectedRoute>;
}
