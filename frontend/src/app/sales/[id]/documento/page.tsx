"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { toast } from "react-toastify";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { WhatsAppMessageDialog } from "@/components/whatsapp/WhatsAppMessageDialog";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { CompanySettings, fetchCompanySettings } from "@/lib/company";
import { downloadSalePdf, fetchSaleById, Sale } from "@/lib/sales";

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

function saleStatus(value: Sale["status"]) {
  const labels: Record<Sale["status"], string> = {
    DRAFT: "Rascunho", PENDING: "Pendente", PARTIALLY_PAID: "Parcialmente pago",
    PAID: "Pago", OVERDUE: "Em atraso", CANCELLED: "Cancelada", REFUNDED: "Estornada",
  };
  return labels[value];
}

function installmentStatus(allocated: number, remaining: number, status?: string) {
  if (status === "CANCELLED") return { label: "Cancelada", className: "bg-zinc-100 text-zinc-600" };
  if (status === "WRITTEN_OFF") return { label: "Baixada", className: "bg-zinc-100 text-zinc-600" };
  if (remaining <= 0 && allocated > 0) return { label: "Paga", className: "bg-emerald-100 text-emerald-800" };
  if (allocated > 0) return { label: "Parcial", className: "bg-amber-100 text-amber-800" };
  return { label: "Pendente", className: "bg-blue-100 text-blue-800" };
}

function SaleDocumentContent() {
  const { id } = useParams<{ id: string }>();
  const { token } = useAuth();
  const [sale, setSale] = useState<Sale | null>(null);
  const [company, setCompany] = useState<CompanySettings | null>(null);
  const [error, setError] = useState("");
  const [downloadingPdf, setDownloadingPdf] = useState(false);
  const [whatsAppOpen, setWhatsAppOpen] = useState(false);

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

  const installments = sale
    ? sale.receivables.length > 0
      ? sale.receivables.map((receivable) => ({
          id: receivable.id,
          installmentNumber: receivable.installmentNumber,
          installmentCount: receivable.installmentCount,
          dueDate: receivable.dueDate,
          amount: receivable.originalAmount,
          receivable,
        }))
      : sale.installmentSchedule.map((schedule) => ({ ...schedule, receivable: undefined }))
    : [];

  const printLatestSale = async () => {
    if (!token || !id) return;
    try {
      const latestSale = await fetchSaleById(token, id);
      setSale(latestSale);
      await new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve())));
      window.print();
    } catch (cause: unknown) {
      setError(extractAuthErrorMessage(cause));
    }
  };

  const handleDownloadPdf = async () => {
    if (!token || !id) return;
    setDownloadingPdf(true);
    try {
      const blob = await downloadSalePdf(token, id);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `comprovante-venda-${id.slice(0, 8).toLowerCase()}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (cause: unknown) {
      toast.error(extractAuthErrorMessage(cause));
    } finally {
      setDownloadingPdf(false);
    }
  };

  return (
    <ProtectedRoute requiredAccountType="COMPANY">
      <main id="main-content" className="mx-auto w-full max-w-5xl flex-1 px-4 py-8 sm:px-6 print:max-w-none print:p-0">
        <div className="mb-5 flex flex-wrap items-center justify-between gap-2 print:hidden">
          <Link href="/sales" className="text-sm text-zinc-600 underline">
            ← Voltar às vendas
          </Link>
          <div className="flex flex-wrap items-center gap-2">
            {sale && (
              <>
                <button
                  type="button"
                  disabled={downloadingPdf}
                  onClick={() => void handleDownloadPdf()}
                  className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
                >
                  {downloadingPdf ? "Gerando PDF..." : "Baixar PDF"}
                </button>
                <button
                  type="button"
                  onClick={() => setWhatsAppOpen(true)}
                  className="inline-flex items-center gap-1.5 rounded-md border border-emerald-600 bg-emerald-50 px-4 py-2 text-sm font-medium text-emerald-800 hover:bg-emerald-100"
                >
                  <WhatsAppIcon className="h-4 w-4 text-emerald-700" />
                  Enviar PDF via WhatsApp
                </button>
              </>
            )}
            <button
              onClick={() => void printLatestSale()}
              className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white"
            >
              Salvar / imprimir PDF
            </button>
          </div>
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
                    <th className="p-2">Descrição</th>
                    <th className="p-2 text-right">Qtd.</th>
                    <th className="p-2 text-right">Vlr. unit.</th>
                    <th className="p-2 text-right">Total</th>
                  </tr>
                </thead>
                <tbody>
                  {sale.items.map((item) => (
                    <tr key={item.id} className="border-b border-zinc-300">
                      <td className="p-2">{item.description}</td>
                      <td className="p-2 text-right">{quantity(item.quantity)}</td>
                      <td className="p-2 text-right">{money(item.unitPrice)}</td>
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
              <strong className="border-t border-zinc-400 pt-2 text-base">Total original da venda</strong>
              <strong className="border-t border-zinc-400 pt-2 text-right text-base">
                {money(sale.totalAmount)}
              </strong>
            </section>

            <section className="mt-5 grid grid-cols-2 gap-3 border-t border-zinc-400 pt-4 text-sm sm:grid-cols-4">
              <div className="border border-zinc-300 p-3"><p className="text-xs uppercase text-zinc-600">Total da venda</p><strong>{money(sale.totalAmount)}</strong></div>
              <div className="border border-zinc-300 p-3"><p className="text-xs uppercase text-zinc-600">Total pago</p><strong className="text-emerald-800">{money(sale.allocatedAmount)}</strong></div>
              <div className="border border-zinc-300 p-3"><p className="text-xs uppercase text-zinc-600">Saldo restante</p><strong>{money(sale.outstandingAmount)}</strong></div>
              <div className="border border-zinc-300 p-3"><p className="text-xs uppercase text-zinc-600">Status atual</p><strong>{saleStatus(sale.status)}</strong></div>
            </section>

            {(sale.installmentSchedule.length > 0 || sale.receivables.length > 0) && (
              <section className="mt-5 border-t border-zinc-400 pt-3">
                <h2 className="mb-2 text-xs font-bold uppercase tracking-wide">Plano de parcelas e pagamentos</h2>
                <table className="w-full border-collapse text-left text-xs">
                  <thead><tr className="border-y border-zinc-500 bg-zinc-100"><th className="p-2">Parcela</th><th className="p-2">Vencimento</th><th className="p-2 text-right">Valor</th><th className="p-2 text-right">Pago</th><th className="p-2 text-right">Restante</th><th className="p-2">Status</th></tr></thead>
                  <tbody>{installments.map((installment) => {
                    const receivable = installment.receivable;
                    const paid = Number(receivable?.allocatedAmount ?? "0");
                    const remaining = Number(receivable?.outstandingAmount ?? installment.amount);
                    const status = installmentStatus(paid, remaining, receivable?.status);
                    return <tr key={installment.id} className="border-b border-zinc-300"><td className="p-2">{installment.installmentNumber}/{installment.installmentCount}</td><td className="p-2">{date(installment.dueDate)}</td><td className="p-2 text-right">{money(receivable?.originalAmount ?? installment.amount)}</td><td className="p-2 text-right">{money(receivable?.allocatedAmount ?? "0")}</td><td className="p-2 text-right">{money(receivable?.outstandingAmount ?? installment.amount)}</td><td className="p-2"><span className={`rounded-full px-2 py-1 font-semibold ${status.className}`}>{status.label}</span></td></tr>;
                  })}</tbody>
                </table>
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

        <WhatsAppMessageDialog
          open={whatsAppOpen}
          token={token}
          customers={[]}
          sale={sale}
          initialMode="DOCUMENT"
          initialUseLatestSalePdf
          onClose={() => setWhatsAppOpen(false)}
        />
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
