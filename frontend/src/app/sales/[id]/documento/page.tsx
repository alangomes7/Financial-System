"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { ProtectedRoute } from "@/components/protected-route";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { CompanySettings, fetchCompanySettings } from "@/lib/company";
import { fetchSaleById, Sale } from "@/lib/sales";

function money(value: string) {
  return Number(value || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

function date(value: string) {
  const [year, month, day] = value.split("-");
  return `${day}/${month}/${year}`;
}

function quantity(value: string) {
  return Number(value).toLocaleString("pt-BR", { maximumFractionDigits: 4 });
}

function SaleDocumentContent() {
  const { id } = useParams<{ id: string }>();
  const { token } = useAuth();
  const [sale, setSale] = useState<Sale | null>(null);
  const [company, setCompany] = useState<CompanySettings | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!token || !id) return;
    fetchSaleById(token, id)
      .then(setSale)
      .catch((cause: unknown) => {
        setError(extractAuthErrorMessage(cause));
      });
    fetchCompanySettings(token)
      .then(setCompany)
      .catch(() => {
        // Optional emitter profile fallback
      });
  }, [token, id]);

  return (
    <ProtectedRoute requiredAccountType="COMPANY">
      <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-8 sm:px-6 print:max-w-none print:p-0">
        <div className="mb-5 flex items-center justify-between print:hidden">
          <Link href="/sales" className="text-sm text-zinc-600 underline">
            ← Voltar às vendas
          </Link>
          <button
            onClick={() => window.print()}
            className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white"
          >
            Salvar / imprimir PDF
          </button>
        </div>
        {error ? (
          <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-red-800">
            {error}
          </p>
        ) : !sale ? (
          <p>Carregando documento...</p>
        ) : (
          <article className="border-2 border-zinc-800 bg-white p-5 text-zinc-900 print:border print:p-3">
            <header className="grid grid-cols-[1fr_auto] gap-4 border-b-2 border-zinc-800 pb-4">
              <div>
                <p className="text-xs font-bold uppercase tracking-widest">
                  Documento auxiliar de venda
                </p>
                <h1 className="mt-2 text-2xl font-bold">Comprovante de venda</h1>
                <p className="mt-1 text-sm">
                  Documento sem validade fiscal. Não substitui NF-e ou DANFE autorizado pela SEFAZ.
                </p>
              </div>
              <div className="min-w-40 border-l border-zinc-400 pl-4 text-right">
                <p className="text-xs uppercase text-zinc-600">Venda</p>
                <p className="text-xl font-bold">#{sale.id.slice(0, 8).toUpperCase()}</p>
                <p className="mt-2 text-xs uppercase text-zinc-600">Data de emissão</p>
                <p className="font-semibold">{date(sale.saleDate)}</p>
              </div>
            </header>

            <section className="grid grid-cols-2 gap-4 border-b border-zinc-400 py-4 text-sm">
              <div>
                <h2 className="mb-2 text-xs font-bold uppercase tracking-wide">Emitente</h2>
                {company ? (
                  <>
                    <p className="font-semibold">{company.legalName}</p>
                    {company.displayName !== company.legalName && <p>{company.displayName}</p>}
                    {company.contactAddress && <p>{company.contactAddress}</p>}
                    {(company.contactPhone || company.contactEmail) && (
                      <p>
                        {[company.contactPhone, company.contactEmail].filter(Boolean).join(" · ")}
                      </p>
                    )}
                  </>
                ) : (
                  <>
                    <p className="font-semibold">Sistema de Gestão Financeira</p>
                    <p>Dados cadastrais do emitente não configurados</p>
                  </>
                )}
              </div>
              <div className="border-l border-zinc-300 pl-4">
                <h2 className="mb-2 text-xs font-bold uppercase tracking-wide">Destinatário</h2>
                <p className="font-semibold">{sale.customerName}</p>
                <p>CPF: {sale.customerCpf || "—"}</p>
              </div>
            </section>

            <section className="py-4">
              <h2 className="mb-2 text-xs font-bold uppercase tracking-wide">
                Dados dos produtos / serviços
              </h2>
              <table className="w-full border-collapse text-left text-xs">
                <thead>
                  <tr className="border-y border-zinc-500 bg-zinc-100">
                    <th className="p-2">Código</th>
                    <th className="p-2">Descrição</th>
                    <th className="p-2">Un.</th>
                    <th className="p-2 text-right">Qtd.</th>
                    <th className="p-2 text-right">Vlr. unit.</th>
                    <th className="p-2 text-right">Desconto</th>
                    <th className="p-2 text-right">Total</th>
                  </tr>
                </thead>
                <tbody>
                  {sale.items.map((item) => (
                    <tr key={item.id} className="border-b border-zinc-300">
                      <td className="p-2">{item.code || "—"}</td>
                      <td className="p-2">{item.description}</td>
                      <td className="p-2">{item.unit || "—"}</td>
                      <td className="p-2 text-right">{quantity(item.quantity)}</td>
                      <td className="p-2 text-right">{money(item.unitPrice)}</td>
                      <td className="p-2 text-right">{money(item.discount)}</td>
                      <td className="p-2 text-right">{money(item.netAmount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>

            <section className="ml-auto grid max-w-sm grid-cols-2 gap-x-8 gap-y-1 border-t border-zinc-400 pt-3 text-sm">
              <span>Subtotal</span>
              <span className="text-right">{money(sale.subtotalAmount)}</span>
              <span>Descontos</span>
              <span className="text-right">
                {money((Number(sale.itemDiscountTotal) + Number(sale.saleDiscount)).toFixed(2))}
              </span>
              <span>Encargos adicionais</span>
              <span className="text-right">{money(sale.additionalCharges)}</span>
              <strong className="border-t border-zinc-400 pt-2 text-base">Valor total</strong>
              <strong className="border-t border-zinc-400 pt-2 text-right text-base">
                {money(sale.totalAmount)}
              </strong>
            </section>

            {sale.installmentSchedule.length > 0 && (
              <section className="mt-5 border-t border-zinc-400 pt-3">
                <h2 className="mb-2 text-xs font-bold uppercase tracking-wide">Parcelas</h2>
                <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
                  {sale.installmentSchedule.map((installment) => (
                    <div key={installment.id} className="border border-zinc-300 p-2 text-xs">
                      <strong>
                        {String(installment.installmentNumber).padStart(2, "0")}/
                        {installment.installmentCount}
                      </strong>
                      <span className="float-right">{money(installment.amount)}</span>
                      <p className="mt-1">Vencimento: {date(installment.dueDate)}</p>
                    </div>
                  ))}
                </div>
              </section>
            )}

            {sale.notes && (
              <section className="mt-5 border-t border-zinc-400 pt-3 text-sm">
                <h2 className="text-xs font-bold uppercase tracking-wide">Observações</h2>
                <p className="mt-1 whitespace-pre-wrap">{sale.notes}</p>
              </section>
            )}
            <footer className="mt-8 border-t border-zinc-400 pt-3 text-center text-xs text-zinc-600">
              Comprovante gerado pelo sistema para conferência da venda. Documento sem validade
              fiscal.
            </footer>
          </article>
        )}
      </main>
    </ProtectedRoute>
  );
}

export default function SaleDocumentPage() {
  return (
    <Suspense fallback={<div className="p-8 text-center text-zinc-500">Carregando...</div>}>
      <SaleDocumentContent />
    </Suspense>
  );
}
