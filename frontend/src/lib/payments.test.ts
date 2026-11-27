import { afterEach, describe, expect, it, vi } from "vitest";
import {
  createCashAccount,
  deactivateCashAccount,
  fetchBalanceReconciliation,
  fetchCashFlowSummary,
  fetchPayments,
  postPayment,
  refundPayment,
  reversePayment,
} from "./payments";

const originalFetch = global.fetch;

afterEach(() => {
  global.fetch = originalFetch;
  vi.restoreAllMocks();
});

describe("payments and cash-flow API client", () => {
  it("sends Idempotency-Key header on payment posting, reversal, and refund", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "pmt-1" }), { status: 201 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "rev-1" }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "ref-1" }), { status: 201 }));
    global.fetch = fetchMock;

    await postPayment(
      "tok-1",
      {
        direction: "RECEIPT",
        amount: "100.00",
        paymentDate: "2026-11-26",
        method: "PIX",
        allocations: [{ receivableId: "rec-1", amount: "100.00" }],
      },
      "idem-123",
    );

    await reversePayment("tok-1", "pmt-1", "Estorno solicitado", "2026-11-26", "idem-rev-123");

    await refundPayment(
      "tok-1",
      "pmt-1",
      {
        amount: "50.00",
        paymentDate: "2026-11-26",
        method: "PIX",
        reason: "Reembolso parcial",
      },
      "idem-ref-123",
    );

    expect(fetchMock).toHaveBeenCalledTimes(3);
    expect((fetchMock.mock.calls[0][1]?.headers as Record<string, string>)["Idempotency-Key"]).toBe(
      "idem-123",
    );
    expect((fetchMock.mock.calls[1][1]?.headers as Record<string, string>)["Idempotency-Key"]).toBe(
      "idem-rev-123",
    );
    expect((fetchMock.mock.calls[2][1]?.headers as Record<string, string>)["Idempotency-Key"]).toBe(
      "idem-ref-123",
    );
  });

  it("queries payments with filters, pagination, and sort", async () => {
    const fetchMock = vi.fn().mockResolvedValueOnce(
      new Response(JSON.stringify({ content: [], totalElements: 0, totalPages: 0 }), {
        status: 200,
      }),
    );
    global.fetch = fetchMock;

    await fetchPayments("tok-1", {
      direction: "RECEIPT",
      status: "POSTED",
      method: "PIX",
      dateFrom: "2026-11-01",
      dateTo: "2026-11-30",
      page: 1,
      size: 10,
      sort: "amount,desc",
    });

    const url = new URL(String(fetchMock.mock.calls[0][0]));
    expect(url.pathname).toBe("/api/v1/finance/payments");
    expect(url.searchParams.get("direction")).toBe("RECEIPT");
    expect(url.searchParams.get("status")).toBe("POSTED");
    expect(url.searchParams.get("method")).toBe("PIX");
    expect(url.searchParams.get("page")).toBe("1");
    expect(url.searchParams.get("size")).toBe("10");
    expect(url.searchParams.get("sort")).toBe("amount,desc");
  });

  it("manages cash accounts via create and deactivate endpoints", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: "ca-1", name: "Caixa Principal" }), { status: 201 }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    global.fetch = fetchMock;

    const created = await createCashAccount("tok-1", {
      name: "Caixa Principal",
      channelType: "CASH_BOX",
      openingBalance: "500.00",
    });
    await deactivateCashAccount("tok-1", "ca-1");

    expect(created.id).toBe("ca-1");
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe(
      "/api/v1/finance/cash-accounts",
    );
    expect(fetchMock.mock.calls[1][1]?.method).toBe("DELETE");
  });

  it("queries cash flow summary and reconciliation endpoints", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ accountingBasis: "CASH_BASIS" }), { status: 200 }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ balanced: true, discrepancies: [] }), { status: 200 }),
      );
    global.fetch = fetchMock;

    const cf = await fetchCashFlowSummary("tok-1", {
      dateFrom: "2026-11-01",
      dateTo: "2026-11-30",
    });
    const rec = await fetchBalanceReconciliation("tok-1");

    expect(cf.accountingBasis).toBe("CASH_BASIS");
    expect(rec.balanced).toBe(true);
    expect(String(fetchMock.mock.calls[0][0])).toContain(
      "/api/v1/finance/cash-flow?dateFrom=2026-11-01&dateTo=2026-11-30",
    );
    expect(String(fetchMock.mock.calls[1][0])).toContain("/api/v1/finance/reconciliation");
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe(
      "/api/v1/finance/cash-flow",
    );
    expect(new URL(String(fetchMock.mock.calls[1][0])).pathname).toBe(
      "/api/v1/finance/reconciliation",
    );
  });
});
