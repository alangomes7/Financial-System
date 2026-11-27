import { afterEach, describe, expect, it, vi } from "vitest";
import {
  cancelExpense,
  createExpense,
  fetchExpenses,
  fetchPayables,
  recordPayablePayment,
  uploadExpenseAttachment,
} from "./expenses";

const originalFetch = global.fetch;

afterEach(() => {
  global.fetch = originalFetch;
  vi.restoreAllMocks();
});

describe("expenses API client", () => {
  it("builds expense list query parameters and sends bearer token", async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          content: [],
          page: 0,
          size: 20,
          totalElements: 0,
          totalPages: 0,
          first: true,
          last: true,
        }),
        { status: 200 },
      ),
    );
    global.fetch = fetchMock;

    await fetchExpenses("tok-123", {
      search: "aluguel",
      status: "POSTED",
      recurring: true,
      page: 1,
      size: 10,
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toContain("/api/v1/finance/expenses?");
    expect(String(url)).toContain("search=aluguel");
    expect(String(url)).toContain("status=POSTED");
    expect(String(url)).toContain("recurring=true");
    expect((init?.headers as Record<string, string>).Authorization).toBe("Bearer tok-123");
  });

  it("posts expense creation and payable payment payloads", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "exp-1" }), { status: 201 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "pay-1" }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "exp-1" }), { status: 200 }));
    global.fetch = fetchMock;

    await createExpense("tok-123", {
      categoryId: "cat-1",
      supplierId: "sup-1",
      description: "Energia elétrica",
      amount: "450.00",
      issueDate: "2026-11-20",
      dueDate: "2026-12-05",
      recurring: false,
    });

    await recordPayablePayment("tok-123", "pay-1", {
      amount: "200.00",
      paymentDate: "2026-11-26",
      method: "PIX",
      reference: "PIX-99",
    });

    await cancelExpense("tok-123", "exp-1", "Lançamento duplicado");

    expect(fetchMock).toHaveBeenCalledTimes(3);
    expect(String(fetchMock.mock.calls[0][0])).toContain("/api/v1/finance/expenses");
    expect(String(fetchMock.mock.calls[1][0])).toContain(
      "/api/v1/finance/payables/pay-1/payments",
    );
    expect(String(fetchMock.mock.calls[2][0])).toContain(
      "/api/v1/finance/expenses/exp-1/cancel",
    );
    expect(new URL(String(fetchMock.mock.calls[1][0])).pathname).toBe(
      "/api/v1/finance/payables/pay-1/payments",
    );
  });

  it("uploads expense attachment using multipart form data and lists payables by status", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: "att-1" }), { status: 201 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            content: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
            first: true,
            last: true,
          }),
          { status: 200 },
        ),
      );
    global.fetch = fetchMock;

    const file = new File(["%PDF-1.7"], "nota.pdf", { type: "application/pdf" });
    await uploadExpenseAttachment("tok-123", "exp-1", file);
    await fetchPayables("tok-123", { status: "OVERDUE" });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    const [uploadUrl, uploadInit] = fetchMock.mock.calls[0];
    expect(String(uploadUrl)).toContain("/api/v1/finance/expenses/exp-1/attachments");
    expect(new URL(String(uploadUrl)).pathname).toBe(
      "/api/v1/finance/expenses/exp-1/attachments",
    );
    expect(uploadInit?.body).toBeInstanceOf(FormData);
    expect(String(fetchMock.mock.calls[1][0])).toContain("status=OVERDUE");
  });
});
