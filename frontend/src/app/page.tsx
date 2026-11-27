"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { ProtectedRoute } from "@/components/protected-route";
import { UserNav } from "@/components/user-nav";
import { useAuth } from "@/lib/auth-context";
import { extractAuthErrorMessage } from "@/lib/auth";
import { AccountPayable, fetchPayables } from "@/lib/expenses";
import {
  DASHBOARD_METRIC_DEFINITIONS,
  DashboardPeriod,
  DashboardPreset,
  formatCentsAsBRL,
  getDashboardPeriod,
  getDashboardPresetPeriod,
  parseMoneyToCents,
  sumMoney,
} from "@/lib/dashboard";
import { AccountReceivable, fetchReceivables, PaymentMethod } from "@/lib/sales";
import {
  BalanceReconciliation,
  CashFlowSummary,
  fetchBalanceReconciliation,
  fetchCashAccounts,
  fetchCashFlowSummary,
} from "@/lib/payments";
import { PageResponse } from "@/lib/products";

interface DashboardData {
  reconciliation: BalanceReconciliation;
  periodCashFlow: CashFlowSummary;
  overdueReceivables: bigint;
  overduePayables: bigint;
  cashPosition: bigint;
}

type DashboardLoadState =
  | { key: string; status: "success"; data: DashboardData }
  | { key: string; status: "error"; message: string };

const PRESET_OPTIONS: ReadonlyArray<{ id: DashboardPreset; label: string }> = [
  { id: "CURRENT_MONTH", label: "Mês atual" },
  { id: "LAST_30_DAYS", label: "Últimos 30 dias" },
  { id: "PREVIOUS_MONTH", label: "Mês anterior" },
  { id: "YEAR_TO_DATE", label: "Ano atual" },
];

function paymentMethodLabel(method: PaymentMethod): string {
  switch (method) {
    case "PIX":
      return "PIX";
    case "BANK_TRANSFER":
      return "Transferência bancária";
    case "BOLETO":
      return "Boleto";
    case "CASH":
      return "Dinheiro";
    case "CREDIT_CARD":
      return "Cartão de crédito";
    case "DEBIT_CARD":
      return "Cartão de débito";
    default:
      return "Outro";
  }
}

async function sumPages<T>(
  firstPage: PageResponse<T>,
  fetchPage: (page: number) => Promise<PageResponse<T>>,
  amountOf: (item: T) => string,
): Promise<bigint> {
  let total = sumMoney(firstPage.content.map(amountOf));
  const pagesPerBatch = 4;

  for (let start = 1; start < firstPage.totalPages; start += pagesPerBatch) {
    const pageNumbers = Array.from(
      { length: Math.min(pagesPerBatch, firstPage.totalPages - start) },
      (_, index) => start + index,
    );
    const pages = await Promise.all(pageNumbers.map(fetchPage));
    total += sumMoney(pages.flatMap((page) => page.content.map(amountOf)));
  }

  return total;
}

async function fetchDashboardData(
  token: string,
  dateFrom: string,
  dateTo: string,
): Promise<DashboardData> {
  const [
    reconciliation,
    cashAccounts,
    periodCashFlow,
    allTimeCashFlow,
    firstReceivables,
    firstPayables,
  ] = await Promise.all([
    fetchBalanceReconciliation(token),
    fetchCashAccounts(token),
    fetchCashFlowSummary(token, { dateFrom, dateTo }),
    fetchCashFlowSummary(token),
    fetchReceivables(token, {
      status: "OVERDUE",
      page: 0,
      size: 100,
      sort: "dueDate,asc",
    }),
    fetchPayables(token, {
      status: "OVERDUE",
      page: 0,
      size: 100,
      sort: "dueDate,asc",
    }),
  ]);

  const [overdueReceivables, overduePayables] = await Promise.all([
    sumPages(
      firstReceivables,
      (page) =>
        fetchReceivables(token, {
          status: "OVERDUE",
          page,
          size: 100,
          sort: "dueDate,asc",
        }),
      (receivable: AccountReceivable) => receivable.outstandingAmount,
    ),
    sumPages(
      firstPayables,
      (page) =>
        fetchPayables(token, {
          status: "OVERDUE",
          page,
          size: 100,
          sort: "dueDate,asc",
        }),
      (payable: AccountPayable) => payable.outstandingAmount,
    ),
  ]);

  const openingBalance = sumMoney(cashAccounts.map((account) => account.openingBalance));

  return {
    reconciliation,
    periodCashFlow,
    overdueReceivables,
    overduePayables,
    cashPosition: openingBalance + parseMoneyToCents(allTimeCashFlow.netCashMovement),
  };
}

function DashboardCard({
  title,
  amount,
  description,
  href,
  testId,
}: {
  title: string;
  amount: string;
  description: string;
  href?: string;
  testId?: string;
}) {
  const content = (
    <article
      data-testid={testId}
      className="h-full rounded-xl border border-zinc-200 bg-white p-5 shadow-sm"
    >
      <h2 className="text-sm font-medium text-zinc-600">{title}</h2>
      <p className="mt-3 text-2xl font-semibold tracking-tight text-zinc-950">{amount}</p>
      <p className="mt-2 text-xs leading-5 text-zinc-500">{description}</p>
    </article>
  );
  return href ? (
    <Link
      href={href}
      className="block rounded-xl transition hover:shadow-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
    >
      {content}
    </Link>
  ) : (
    content
  );
}

function formatDate(date: string): string {
  const [year, month, day] = date.split("-");
  if (!year || !month || !day) return date;
  return `${day}/${month}/${year}`;
}

export default function Home() {
  const { token, user } = useAuth();
  const canViewFinancials = Boolean(
    user?.roles.some((role) => role === "ADMINISTRATOR" || role === "SUPERUSER"),
  );
  const [period, setPeriod] = useState<DashboardPeriod | null>(null);
  const [appliedPeriod, setAppliedPeriod] = useState<DashboardPeriod | null>(null);
  const [activePreset, setActivePreset] = useState<DashboardPreset | null>("CURRENT_MONTH");
  const [rangeError, setRangeError] = useState<string | null>(null);
  const [loadState, setLoadState] = useState<DashboardLoadState | null>(null);
  const [retry, setRetry] = useState(0);
  const requestKey = appliedPeriod
    ? `${appliedPeriod.dateFrom}/${appliedPeriod.dateTo}/${retry}`
    : `pending/${retry}`;
  const currentLoadState = loadState?.key === requestKey ? loadState : null;
  const data = currentLoadState?.status === "success" ? currentLoadState.data : null;
  const loadError = currentLoadState?.status === "error" ? currentLoadState.message : null;
  const isLoading =
    canViewFinancials && Boolean(token) && (!appliedPeriod || currentLoadState === null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const currentPeriod = getDashboardPeriod();
      setPeriod(currentPeriod);
      setAppliedPeriod(currentPeriod);
    }, 0);
    return () => window.clearTimeout(timer);
  }, []);

  useEffect(() => {
    if (!token || !canViewFinancials || !appliedPeriod) {
      return;
    }

    let active = true;
    fetchDashboardData(token, appliedPeriod.dateFrom, appliedPeriod.dateTo)
      .then((result) => {
        if (active) setLoadState({ key: requestKey, status: "success", data: result });
      })
      .catch((error: unknown) => {
        if (active) {
          setLoadState({
            key: requestKey,
            status: "error",
            message: extractAuthErrorMessage(error),
          });
        }
      });

    return () => {
      active = false;
    };
  }, [token, canViewFinancials, appliedPeriod, requestKey]);

  function applyPreset(preset: DashboardPreset) {
    const nextPeriod = getDashboardPresetPeriod(preset);
    setActivePreset(preset);
    setPeriod(nextPeriod);
    setRangeError(null);
    setAppliedPeriod(nextPeriod);
  }

  function applyDateRange(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!period) return;
    if (period.dateTo < period.dateFrom) {
      setRangeError("A data final deve ser igual ou posterior à data inicial.");
      return;
    }
    setRangeError(null);
    setActivePreset(null);
    setAppliedPeriod(period);
  }

  const totalOverdue = data
    ? formatCentsAsBRL(data.overdueReceivables + data.overduePayables)
    : "—";

  return (
    <ProtectedRoute>
      <main
        id="main-content"
        className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-8 px-4 py-8 sm:px-6 lg:px-8"
      >
        <header className="flex flex-col gap-4 border-b border-zinc-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <p className="text-sm font-medium uppercase tracking-wide text-zinc-500">
              Painel financeiro
            </p>
            <h1 className="mt-1 text-3xl font-semibold tracking-tight text-zinc-950">
              Visão geral
            </h1>
            <p className="mt-2 text-sm text-zinc-600">
              Saldos atuais e movimentações financeiras da empresa.
            </p>
          </div>
          <UserNav />
        </header>

        {!canViewFinancials ? (
          <section
            role="status"
            className="rounded-xl border border-amber-200 bg-amber-50 p-5 text-sm text-amber-900"
          >
            Os indicadores financeiros estão disponíveis para administradores.
          </section>
        ) : (
          <>
            <section aria-labelledby="balance-heading">
              <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
                <div>
                  <h2 id="balance-heading" className="text-lg font-semibold text-zinc-900">
                    Saldos atuais
                  </h2>
                  <p className="mt-1 text-sm text-zinc-600">
                    Obrigações em aberto são um retrato atual e não variam com o período abaixo.
                  </p>
                </div>
                {data?.reconciliation.balanced === false && (
                  <p role="status" className="text-sm font-medium text-amber-800">
                    A reconciliação encontrou divergências nos saldos.
                  </p>
                )}
              </div>

              {isLoading && !data ? (
                <div
                  role="status"
                  aria-live="polite"
                  className="rounded-xl border border-zinc-200 bg-white p-6 text-sm text-zinc-600"
                >
                  Carregando indicadores financeiros…
                </div>
              ) : loadError ? (
                <div
                  role="alert"
                  className="rounded-xl border border-red-200 bg-red-50 p-5 text-sm text-red-800"
                >
                  <p>Não foi possível carregar o painel: {loadError}</p>
                  <button
                    type="button"
                    onClick={() => setRetry((current) => current + 1)}
                    className="mt-3 rounded-md border border-red-300 px-3 py-2 font-medium hover:bg-red-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-800"
                  >
                    Tentar novamente
                  </button>
                </div>
              ) : data ? (
                <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
                  <DashboardCard
                    testId="card-receivables"
                    title="Contas a receber"
                    amount={formatCentsAsBRL(
                      parseMoneyToCents(data.reconciliation.totalReceivableOutstanding),
                    )}
                    description="Saldo em aberto conciliado com os pagamentos."
                    href="/receivables"
                  />
                  <DashboardCard
                    testId="card-payables"
                    title="Contas a pagar"
                    amount={formatCentsAsBRL(
                      parseMoneyToCents(data.reconciliation.totalPayableOutstanding),
                    )}
                    description="Saldo em aberto conciliado com os pagamentos."
                    href="/payables"
                  />
                  <DashboardCard
                    testId="card-overdue"
                    title="Valores vencidos"
                    amount={totalOverdue}
                    description={`A receber: ${formatCentsAsBRL(data.overdueReceivables)} · A pagar: ${formatCentsAsBRL(data.overduePayables)}`}
                    href="/receivables"
                  />
                  <DashboardCard
                    testId="card-cash-position"
                    title="Posição de caixa"
                    amount={formatCentsAsBRL(data.cashPosition)}
                    description="Saldos de abertura mais movimentação líquida histórica registrada."
                    href="/payments"
                  />
                </div>
              ) : null}
            </section>

            <section
              aria-labelledby="cash-flow-heading"
              className="rounded-xl border border-zinc-200 bg-white p-5 shadow-sm sm:p-6"
            >
              <div className="flex flex-col gap-5 lg:flex-row lg:items-end lg:justify-between">
                <div>
                  <h2 id="cash-flow-heading" className="text-lg font-semibold text-zinc-900">
                    Fluxo de caixa do período
                  </h2>
                  <p className="mt-1 max-w-2xl text-sm leading-6 text-zinc-600">
                    Regime de caixa: recebimentos menos pagamentos pela data da transação. Não
                    representa lucro.
                  </p>
                </div>
                <form
                  onSubmit={applyDateRange}
                  className="grid gap-3 sm:grid-cols-[1fr_1fr_auto] sm:items-end"
                >
                  <label className="text-sm font-medium text-zinc-700">
                    De
                    <input
                      type="date"
                      required
                      value={period?.dateFrom ?? ""}
                      disabled={!period}
                      onChange={(event) => {
                        const dateFrom = event.target.value;
                        setPeriod((current) => (current ? { ...current, dateFrom } : current));
                      }}
                      className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm"
                    />
                  </label>
                  <label className="text-sm font-medium text-zinc-700">
                    Até
                    <input
                      type="date"
                      required
                      value={period?.dateTo ?? ""}
                      disabled={!period}
                      onChange={(event) => {
                        const dateTo = event.target.value;
                        setPeriod((current) => (current ? { ...current, dateTo } : current));
                      }}
                      className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm"
                    />
                  </label>
                  <button
                    type="submit"
                    disabled={!period}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
                  >
                    Aplicar
                  </button>
                </form>
              </div>

              <div className="mt-4 flex flex-wrap gap-2" role="group" aria-label="Períodos rápidos">
                {PRESET_OPTIONS.map((preset) => (
                  <button
                    key={preset.id}
                    type="button"
                    aria-pressed={activePreset === preset.id}
                    onClick={() => applyPreset(preset.id)}
                    className={`rounded-full border px-3 py-1 text-xs font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 ${
                      activePreset === preset.id
                        ? "border-zinc-900 bg-zinc-900 text-white"
                        : "border-zinc-300 bg-white text-zinc-700 hover:bg-zinc-100"
                    }`}
                  >
                    {preset.label}
                  </button>
                ))}
              </div>

              {rangeError && (
                <p role="alert" className="mt-3 text-sm text-red-700">
                  {rangeError}
                </p>
              )}
              {loadError && data && (
                <p role="alert" className="mt-4 text-sm text-red-700">
                  Não foi possível atualizar o período selecionado: {loadError}
                </p>
              )}
              {isLoading && (
                <p role="status" aria-live="polite" className="mt-6 text-sm text-zinc-500">
                  Carregando movimentações…
                </p>
              )}
              {data && !isLoading && !loadError && (
                <>
                  <p className="mt-5 text-xs text-zinc-500">
                    Período aplicado: {formatDate(appliedPeriod?.dateFrom ?? "")} a{" "}
                    {formatDate(appliedPeriod?.dateTo ?? "")}
                  </p>
                  {data.periodCashFlow.postedTransactionCount === 0 ? (
                    <p className="mt-3 rounded-lg bg-zinc-50 p-4 text-sm text-zinc-600">
                      Nenhuma movimentação postada neste período.
                    </p>
                  ) : (
                    <>
                      <dl className="mt-4 grid gap-4 sm:grid-cols-3">
                        <div className="rounded-lg bg-zinc-50 p-4">
                          <dt className="text-sm text-zinc-600">Entradas</dt>
                          <dd
                            data-testid="cashflow-inflows"
                            className="mt-1 text-xl font-semibold text-emerald-700"
                          >
                            {formatCentsAsBRL(parseMoneyToCents(data.periodCashFlow.totalInflows))}
                          </dd>
                        </div>
                        <div className="rounded-lg bg-zinc-50 p-4">
                          <dt className="text-sm text-zinc-600">Saídas</dt>
                          <dd
                            data-testid="cashflow-outflows"
                            className="mt-1 text-xl font-semibold text-red-700"
                          >
                            {formatCentsAsBRL(parseMoneyToCents(data.periodCashFlow.totalOutflows))}
                          </dd>
                        </div>
                        <div className="rounded-lg bg-zinc-50 p-4">
                          <dt className="text-sm text-zinc-600">Movimentação líquida</dt>
                          <dd
                            data-testid="cashflow-net"
                            className="mt-1 text-xl font-semibold text-zinc-950"
                          >
                            {formatCentsAsBRL(
                              parseMoneyToCents(data.periodCashFlow.netCashMovement),
                            )}
                          </dd>
                        </div>
                      </dl>

                      {(data.periodCashFlow.byMethod.length > 0 ||
                        data.periodCashFlow.byCashAccount.length > 0) && (
                        <div className="mt-6 grid gap-4 lg:grid-cols-2">
                          {data.periodCashFlow.byMethod.length > 0 && (
                            <div className="rounded-lg border border-zinc-200 p-4">
                              <h3 className="text-sm font-semibold text-zinc-900">
                                Por método de pagamento
                              </h3>
                              <div className="mt-3 overflow-x-auto">
                                <table className="w-full text-left text-xs">
                                  <thead className="border-b border-zinc-200 text-zinc-500">
                                    <tr>
                                      <th className="py-1.5 pr-3 font-medium">Método</th>
                                      <th className="py-1.5 pr-3 text-right font-medium">
                                        Entradas
                                      </th>
                                      <th className="py-1.5 pr-3 text-right font-medium">Saídas</th>
                                      <th className="py-1.5 text-right font-medium">Líquido</th>
                                    </tr>
                                  </thead>
                                  <tbody className="divide-y divide-zinc-100">
                                    {data.periodCashFlow.byMethod.map((row) => (
                                      <tr key={row.method}>
                                        <td className="py-2 pr-3 font-medium text-zinc-800">
                                          {paymentMethodLabel(row.method)}
                                        </td>
                                        <td className="py-2 pr-3 text-right text-emerald-700">
                                          {formatCentsAsBRL(parseMoneyToCents(row.inflows))}
                                        </td>
                                        <td className="py-2 pr-3 text-right text-red-700">
                                          {formatCentsAsBRL(parseMoneyToCents(row.outflows))}
                                        </td>
                                        <td className="py-2 text-right font-medium text-zinc-900">
                                          {formatCentsAsBRL(parseMoneyToCents(row.netCashMovement))}
                                        </td>
                                      </tr>
                                    ))}
                                  </tbody>
                                </table>
                              </div>
                            </div>
                          )}

                          {data.periodCashFlow.byCashAccount.length > 0 && (
                            <div className="rounded-lg border border-zinc-200 p-4">
                              <h3 className="text-sm font-semibold text-zinc-900">
                                Por conta de caixa
                              </h3>
                              <div className="mt-3 overflow-x-auto">
                                <table className="w-full text-left text-xs">
                                  <thead className="border-b border-zinc-200 text-zinc-500">
                                    <tr>
                                      <th className="py-1.5 pr-3 font-medium">Conta</th>
                                      <th className="py-1.5 pr-3 text-right font-medium">
                                        Entradas
                                      </th>
                                      <th className="py-1.5 pr-3 text-right font-medium">Saídas</th>
                                      <th className="py-1.5 text-right font-medium">Líquido</th>
                                    </tr>
                                  </thead>
                                  <tbody className="divide-y divide-zinc-100">
                                    {data.periodCashFlow.byCashAccount.map((row) => (
                                      <tr key={row.cashAccountId ?? row.cashAccountName}>
                                        <td className="py-2 pr-3 font-medium text-zinc-800">
                                          {row.cashAccountName}
                                        </td>
                                        <td className="py-2 pr-3 text-right text-emerald-700">
                                          {formatCentsAsBRL(parseMoneyToCents(row.inflows))}
                                        </td>
                                        <td className="py-2 pr-3 text-right text-red-700">
                                          {formatCentsAsBRL(parseMoneyToCents(row.outflows))}
                                        </td>
                                        <td className="py-2 text-right font-medium text-zinc-900">
                                          {formatCentsAsBRL(parseMoneyToCents(row.netCashMovement))}
                                        </td>
                                      </tr>
                                    ))}
                                  </tbody>
                                </table>
                              </div>
                            </div>
                          )}
                        </div>
                      )}
                    </>
                  )}
                  <p className="mt-4 text-xs leading-5 text-zinc-500">
                    Base: {data.periodCashFlow.accountingBasis} · Campo de data:{" "}
                    {data.periodCashFlow.dateField} · Valores fornecidos pelo relatório do backend.
                  </p>
                </>
              )}
            </section>

            <section
              aria-labelledby="definitions-heading"
              className="rounded-xl border border-zinc-200 bg-white p-5 shadow-sm sm:p-6"
            >
              <details>
                <summary
                  id="definitions-heading"
                  className="cursor-pointer text-sm font-semibold text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900"
                >
                  Definições dos indicadores e semântica de datas
                </summary>
                <dl className="mt-4 grid gap-4 md:grid-cols-2">
                  {DASHBOARD_METRIC_DEFINITIONS.map((metric) => (
                    <div
                      key={metric.id}
                      className="rounded-lg border border-zinc-100 bg-zinc-50 p-4"
                    >
                      <dt className="text-sm font-semibold text-zinc-900">{metric.title}</dt>
                      <dd className="mt-1 text-xs leading-5 text-zinc-700">
                        <p>
                          <strong>Fórmula:</strong> {metric.formula}
                        </p>
                        <p className="mt-1">
                          <strong>Data:</strong> {metric.dateSemantics}
                        </p>
                        <p className="mt-1 text-zinc-500">
                          <strong>Fonte:</strong> {metric.source}
                        </p>
                      </dd>
                    </div>
                  ))}
                </dl>
              </details>
            </section>
          </>
        )}
      </main>
    </ProtectedRoute>
  );
}
