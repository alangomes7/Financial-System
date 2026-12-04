"use client";

import { useEffect, useState } from "react";
import { ProtectedRoute } from "@/components/protected-route";
import { extractAuthErrorMessage } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";
import { fetchNegotiations, Negotiation, NegotiationStatus } from "@/lib/negotiations";

const labels: Record<NegotiationStatus, string> = {
  OPEN: "Aberta",
  AGREED: "Acordada",
  PROMISE_BROKEN: "Promessa quebrada",
  CLOSED: "Encerrada",
  CANCELLED: "Cancelada",
};

export default function NegotiationsPage() {
  const { token } = useAuth();
  const [items, setItems] = useState<Negotiation[]>([]);
  const [overdue, setOverdue] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!token) return;
    fetchNegotiations(token, {
      overdue: overdue || undefined,
      pendingFollowUp: pending || undefined,
      size: 50,
    })
      .then((p) => setItems(p.content))
      .catch((e) => setError(extractAuthErrorMessage(e)))
      .finally(() => setLoading(false));
  }, [token, overdue, pending]);

  return (
    <ProtectedRoute requiredAccountType="COMPANY">
      <main id="main-content" className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-sm text-zinc-500">Cobrança</p>
            <h1 className="text-2xl font-semibold text-zinc-900">
              Negociações e acompanhamentos
            </h1>
          </div>
          <div className="flex gap-2 text-sm">
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={pending}
                onChange={(e) => setPending(e.target.checked)}
              />{" "}
              Pendentes
            </label>
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={overdue}
                onChange={(e) => setOverdue(e.target.checked)}
              />{" "}
              Em atraso
            </label>
          </div>
        </div>
        {error && (
          <p className="mt-4 rounded border border-red-200 bg-red-50 p-3 text-sm text-red-800">
            {error}
          </p>
        )}
        <section className="mt-6 overflow-hidden rounded-lg border border-zinc-200 bg-white shadow-sm">
          {loading ? (
            <p className="p-6 text-sm text-zinc-500">Carregando...</p>
          ) : items.length === 0 ? (
            <p className="p-6 text-sm text-zinc-500">Nenhuma negociação encontrada.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="bg-zinc-50 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-4 py-3">Cliente</th>
                    <th className="px-4 py-3">Responsável</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Próximo contato</th>
                    <th className="px-4 py-3">Interações</th>
                    <th className="px-4 py-3">Resultado</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {items.map((n) => (
                    <tr key={n.id} className={n.overdue ? "bg-red-50/50" : ""}>
                      <td className="px-4 py-3 font-medium">{n.customerName}</td>
                      <td className="px-4 py-3 text-zinc-700">{n.responsibleName || "—"}</td>
                      <td className="px-4 py-3">{labels[n.status]}</td>
                      <td
                        className={`px-4 py-3 ${n.overdue ? "font-semibold text-red-700" : ""}`}
                      >
                        {n.nextFollowUpDate || "—"}
                      </td>
                      <td className="px-4 py-3">{n.interactions.length}</td>
                      <td className="max-w-sm px-4 py-3 text-zinc-600">{n.outcome || "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </main>
    </ProtectedRoute>
  );
}
