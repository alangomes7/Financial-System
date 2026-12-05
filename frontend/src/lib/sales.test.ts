import { describe, expect, it, vi } from "vitest";
import {
  AccountReceivable,
  cancelReceivable,
  cancelSale,
  confirmSale,
  createSale,
  fetchReceivableById,
  fetchReceivables,
  fetchSaleById,
  fetchSaleReceivables,
  fetchSales,
  recordReceivablePayment,
  recordSalePayment,
  Sale,
  writeOffReceivable,
} from "./sales";

const sampleReceivable: AccountReceivable = {
  id: "rec-1",
  saleId: "sale-1",
  customerId: "cust-1",
  customerName: "Cliente Exemplo",
  customerCpf: "52998224725",
  customerPhone: null,
  installmentNumber: 1,
  installmentCount: 2,
  originalAmount: "500.00",
  allocatedAmount: "200.00",
  outstandingAmount: "300.00",
  dueDate: "2026-12-10",
  persistedStatus: "PARTIALLY_PAID",
  status: "PARTIALLY_PAID",
  overdue: false,
  cancellationReason: null,
  cancelledAt: null,
  cancelledBy: null,
  writeOff: null,
  paymentHistory: [
    {
      id: "alloc-1",
      paymentId: "pay-1",
      receivableId: "rec-1",
      amount: "200.00",
      paymentDate: "2026-11-26",
      method: "PIX",
      reference: "PIX-001",
      status: "POSTED",
      createdAt: "2026-11-26T10:00:00Z",
    },
  ],
  createdAt: "2026-11-26T10:00:00Z",
  updatedAt: "2026-11-26T10:05:00Z",
};

const sampleSale: Sale = {
  id: "sale-1",
  customerId: "cust-1",
  customerName: "Cliente Exemplo",
  customerCpf: "52998224725",
  customerPhone: null,
  saleDate: "2026-11-26",
  persistedStatus: "PARTIALLY_PAID",
  status: "PARTIALLY_PAID",
  subtotalAmount: "1050.00",
  itemDiscountTotal: "50.00",
  saleDiscount: "20.00",
  additionalCharges: "20.00",
  totalAmount: "1000.00",
  allocatedAmount: "200.00",
  outstandingAmount: "800.00",
  notes: "Venda em 2 parcelas",
  cancellationReason: null,
  cancelledAt: null,
  cancelledBy: null,
  items: [
    {
      id: "item-1",
      productId: "prod-1",
      kind: "PRODUCT",
      code: "001",
      description: "Produto Exemplo",
      unit: "UN",
      quantity: "2.0000",
      unitPrice: "525.0000",
      grossAmount: "1050.00",
      discount: "50.00",
      netAmount: "1000.00",
      createdAt: "2026-11-26T10:00:00Z",
    },
  ],
  installmentSchedule: [
    {
      id: "sched-1",
      installmentNumber: 1,
      installmentCount: 2,
      dueDate: "2026-12-10",
      amount: "500.00",
    },
  ],
  receivables: [sampleReceivable],
  createdAt: "2026-11-26T10:00:00Z",
  updatedAt: "2026-11-26T10:05:00Z",
};

describe("sales and receivables api client", () => {
  it("lists sales with search, customer, status and pagination filters", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        content: [sampleSale],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
      }),
    });

    const result = await fetchSales(
      "token",
      { search: "  Cliente ", status: "PARTIALLY_PAID", page: 0, size: 10 },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(result.content[0].totalAmount).toBe("1000.00");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/sales?search=Cliente&status=PARTIALLY_PAID&page=0&size=10",
      expect.objectContaining({
        cache: "no-store",
      }),
    );
    expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get("Authorization")).toBe(
      "Bearer token",
    );
  });

  it("creates, retrieves, confirms, cancels and records payments on sales", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 201,
        json: async () => sampleSale,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => sampleSale,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleSale, status: "PENDING" }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => sampleSale,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => [sampleReceivable],
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleSale, status: "CANCELLED" }),
      });

    const created = await createSale(
      "token",
      {
        customerId: "cust-1",
        confirmImmediately: true,
        items: [{ productId: "prod-1", quantity: "2.0000", unitPrice: "525.0000", discount: "50.00" }],
        saleDiscount: "20.00",
        additionalCharges: "20.00",
        installmentCount: 2,
      },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(created.id).toBe("sale-1");

    const fetched = await fetchSaleById(
      "token",
      "sale-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(fetched.outstandingAmount).toBe("800.00");

    const confirmed = await confirmSale(
      "token",
      "sale-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(confirmed.status).toBe("PENDING");

    const paid = await recordSalePayment(
      "token",
      "sale-1",
      { receivableId: "rec-1", amount: "200.00", method: "PIX", reference: "PIX-001" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(paid.allocatedAmount).toBe("200.00");

    const receivables = await fetchSaleReceivables(
      "token",
      "sale-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(receivables).toHaveLength(1);

    const cancelled = await cancelSale(
      "token",
      "sale-1",
      "Cancelamento solicitado pelo cliente",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(cancelled.status).toBe("CANCELLED");
  });

  it("lists, retrieves, pays, cancels and writes off receivables", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          content: [sampleReceivable],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 1,
        }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => sampleReceivable,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleReceivable, status: "PAID", outstandingAmount: "0.00" }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleReceivable, status: "CANCELLED", outstandingAmount: "0.00" }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleReceivable, status: "WRITTEN_OFF", outstandingAmount: "0.00" }),
      });

    const page = await fetchReceivables(
      "token",
      { status: "PARTIALLY_PAID", dueFrom: "2026-12-01", dueTo: "2026-12-31" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(page.content[0].outstandingAmount).toBe("300.00");

    const rec = await fetchReceivableById(
      "token",
      "rec-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(rec.paymentHistory).toHaveLength(1);

    const paid = await recordReceivablePayment(
      "token",
      "rec-1",
      { amount: "300.00", method: "BOLETO" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(paid.status).toBe("PAID");

    const cancelled = await cancelReceivable(
      "token",
      "rec-1",
      "Erro de lançamento",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(cancelled.status).toBe("CANCELLED");

    const writtenOff = await writeOffReceivable(
      "token",
      "rec-1",
      "Saldo incobrável",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(writtenOff.status).toBe("WRITTEN_OFF");
  });
});
