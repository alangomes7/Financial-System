export interface DashboardPeriod {
  dateFrom: string;
  dateTo: string;
}

export type DashboardPreset =
  | "CURRENT_MONTH"
  | "LAST_30_DAYS"
  | "PREVIOUS_MONTH"
  | "YEAR_TO_DATE";

export interface MetricDefinition {
  id: string;
  title: string;
  formula: string;
  dateSemantics: string;
  source: string;
}

export const DASHBOARD_METRIC_DEFINITIONS: readonly MetricDefinition[] = [
  {
    id: "receivables",
    title: "Contas a receber",
    formula: "Soma do saldo em aberto (original - alocações de recebimentos) dos títulos a receber ativos.",
    dateSemantics: "Retrato atual (não varia com o filtro de período do fluxo de caixa).",
    source: "Relatório de reconciliação (/api/v1/finance/reconciliation).",
  },
  {
    id: "payables",
    title: "Contas a pagar",
    formula: "Soma do saldo em aberto (original - alocações de pagamentos) dos títulos a pagar ativos.",
    dateSemantics: "Retrato atual (não varia com o filtro de período do fluxo de caixa).",
    source: "Relatório de reconciliação (/api/v1/finance/reconciliation).",
  },
  {
    id: "overdue",
    title: "Valores vencidos",
    formula: "Soma do saldo em aberto de recebíveis e pagáveis com status VENCIDO (OVERDUE).",
    dateSemantics: "Retrato atual com base na data de vencimento no fuso de São Paulo.",
    source: "Listagens de recebíveis e pagáveis filtradas por status=OVERDUE.",
  },
  {
    id: "cash-position",
    title: "Posição de caixa",
    formula: "Saldos de abertura das contas de caixa + movimentação líquida histórica postada.",
    dateSemantics: "Acumulado histórico em regime de caixa até o momento atual.",
    source: "Contas de caixa (/api/v1/finance/cash-accounts) + Fluxo de caixa total (/api/v1/finance/cash-flow).",
  },
  {
    id: "period-cash-flow",
    title: "Fluxo de caixa do período",
    formula: "Entradas (recebimentos postados) menos Saídas (pagamentos e reembolsos postados). Não representa lucro contábil.",
    dateSemantics: "Regime de caixa filtrado pela data do pagamento (paymentDate) entre De e Até.",
    source: "Relatório de fluxo de caixa (/api/v1/finance/cash-flow?dateFrom=...&dateTo=...).",
  },
] as const;

export function getBusinessToday(now = new Date()): string {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(now);
  const part = (type: "year" | "month" | "day") =>
    parts.find((item) => item.type === type)?.value;
  const year = part("year");
  const month = part("month");
  const day = part("day");
  if (!year || !month || !day) {
    throw new Error("Não foi possível determinar a data no fuso de São Paulo.");
  }
  return `${year}-${month}-${day}`;
}

export function getDashboardPeriod(now = new Date()): DashboardPeriod {
  const dateTo = getBusinessToday(now);
  return { dateFrom: `${dateTo.slice(0, 7)}-01`, dateTo };
}

function formatIsoUtcDate(date: Date): string {
  const year = date.getUTCFullYear();
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  const day = String(date.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

export function getDashboardPresetPeriod(
  preset: DashboardPreset,
  now = new Date(),
): DashboardPeriod {
  const today = getBusinessToday(now);
  const [yearStr, monthStr, dayStr] = today.split("-");
  const year = Number(yearStr);
  const month = Number(monthStr);
  const day = Number(dayStr);

  switch (preset) {
    case "CURRENT_MONTH":
      return { dateFrom: `${yearStr}-${monthStr}-01`, dateTo: today };
    case "LAST_30_DAYS": {
      const end = new Date(Date.UTC(year, month - 1, day));
      const start = new Date(end.getTime() - 29 * 24 * 60 * 60 * 1000);
      return { dateFrom: formatIsoUtcDate(start), dateTo: today };
    }
    case "PREVIOUS_MONTH": {
      const firstOfPrevMonth = new Date(Date.UTC(year, month - 2, 1));
      const lastOfPrevMonth = new Date(Date.UTC(year, month - 1, 0));
      return {
        dateFrom: formatIsoUtcDate(firstOfPrevMonth),
        dateTo: formatIsoUtcDate(lastOfPrevMonth),
      };
    }
    case "YEAR_TO_DATE":
      return { dateFrom: `${yearStr}-01-01`, dateTo: today };
  }
}

export function parseMoneyToCents(value: string | number): bigint {
  const normalized = String(value).trim();
  const match = /^([+-]?)(\d+)(?:\.(\d+))?$/.exec(normalized);
  if (!match) {
    throw new Error(`Valor monetário inválido: ${normalized}`);
  }

  const [, sign, whole, fraction = ""] = match;
  const cents = BigInt(whole) * BigInt("100") + BigInt((fraction + "00").slice(0, 2));
  const rounded = fraction[2] && fraction[2] >= "5" ? cents + BigInt("1") : cents;
  return sign === "-" ? -rounded : rounded;
}

export function sumMoney(values: Array<string | number>): bigint {
  return values.reduce((total, value) => total + parseMoneyToCents(value), BigInt("0"));
}

export function formatCentsAsBRL(cents: bigint): string {
  const negative = cents < BigInt("0");
  const absolute = negative ? -cents : cents;
  const whole = (absolute / BigInt("100")).toLocaleString("pt-BR");
  const fraction = String(absolute % BigInt("100")).padStart(2, "0");
  return `${negative ? "-" : ""}R$ ${whole},${fraction}`;
}
