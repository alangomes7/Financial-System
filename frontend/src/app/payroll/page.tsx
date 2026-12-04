"use client";

import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";

export default function PayrollPage() {
  const { account } = useAuth();
  const canManage = account?.accountType === "COMPANY";
  return <ProtectedRoute><main id="main-content" className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-6 px-4 py-8 sm:px-6 lg:px-8"><header className="flex items-end justify-between border-b border-zinc-200 pb-6"><div><p className="text-sm font-medium uppercase tracking-wide text-zinc-500">Registros internos</p><h1 className="mt-1 text-3xl font-semibold">Declarações de pagamento</h1><p className="mt-2 text-sm text-zinc-600">Recipientes, períodos, valores e histórico de geração.</p></div><UserNav /></header>{!canManage ? <div className="rounded-xl border border-amber-200 bg-amber-50 p-5 text-sm text-amber-900">Informações de pagamentos internos estão disponíveis somente para administradores.</div> : <><section className="rounded-xl border border-blue-200 bg-blue-50 p-5 text-sm leading-6 text-blue-950"><strong>Limitação importante:</strong> este módulo gera registros e declarações de pagamento internos. Ele não é um motor de folha brasileira e não calcula CLT, INSS, IRRF, FGTS, eSocial ou outras obrigações legais. Esses requisitos dependem de especificação validada e revisão especializada.</section><section className="rounded-xl border border-zinc-200 bg-white p-5"><h2 className="font-semibold">Campos definidos para a primeira versão</h2><p className="mt-2 text-sm text-zinc-600">Recipiente, documento opcional, contato, período inicial e final, data de pagamento, valor bruto, acréscimos, descontos, valor líquido, descrição, situação e histórico de criação/correção/geração do PDF.</p></section></>}</main></ProtectedRoute>;
}
