import { describe, expect, it } from "vitest";
import {
  DASHBOARD_METRIC_DEFINITIONS,
  formatCentsAsBRL,
  getDashboardPeriod,
  getDashboardPresetPeriod,
  parseMoneyToCents,
  sumMoney,
} from "./dashboard";

describe("dashboard metrics", () => {
  it("uses the current month in the São Paulo timezone", () => {
    expect(getDashboardPeriod(new Date("2026-01-01T02:00:00.000Z"))).toEqual({
      dateFrom: "2025-12-01",
      dateTo: "2025-12-31",
    });
  });

  it("computes preset date ranges accurately across month and year boundaries", () => {
    const ref = new Date("2026-01-15T15:00:00.000Z"); // 2026-01-15 in São Paulo
    expect(getDashboardPresetPeriod("CURRENT_MONTH", ref)).toEqual({
      dateFrom: "2026-01-01",
      dateTo: "2026-01-15",
    });
    expect(getDashboardPresetPeriod("LAST_30_DAYS", ref)).toEqual({
      dateFrom: "2025-12-17",
      dateTo: "2026-01-15",
    });
    expect(getDashboardPresetPeriod("PREVIOUS_MONTH", ref)).toEqual({
      dateFrom: "2025-12-01",
      dateTo: "2025-12-31",
    });
    expect(getDashboardPresetPeriod("YEAR_TO_DATE", ref)).toEqual({
      dateFrom: "2026-01-01",
      dateTo: "2026-01-15",
    });
  });

  it("sums monetary values in cents without floating-point drift", () => {
    expect(sumMoney(["0.10", "0.20", "-0.05"])).toBe(BigInt("25"));
    expect(parseMoneyToCents("1.235")).toBe(BigInt("124"));
    expect(formatCentsAsBRL(BigInt("123456"))).toBe("R$ 1.234,56");
  });

  it("rejects malformed monetary values instead of displaying a false total", () => {
    expect(() => parseMoneyToCents("R$ 10,00")).toThrow("Valor monetário inválido");
  });

  it("documents definitions for all core dashboard metrics", () => {
    const ids = DASHBOARD_METRIC_DEFINITIONS.map((item) => item.id);
    expect(ids).toEqual([
      "receivables",
      "payables",
      "overdue",
      "cash-position",
      "period-cash-flow",
    ]);
  });
});
