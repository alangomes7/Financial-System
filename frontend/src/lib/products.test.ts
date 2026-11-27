import { describe, expect, it, vi } from "vitest";
import {
  createInventoryMovement,
  createProduct,
  deactivateProduct,
  fetchInvoiceLines,
  fetchProductById,
  fetchProducts,
  importInvoiceLines,
  Product,
  updateProduct,
} from "./products";

const sampleProduct: Product = {
  id: "product-1",
  kind: "PRODUCT",
  code: "001",
  description: "Original item description",
  ncm: "00012345",
  cstCsosn: "010",
  cfop: "5102",
  unit: "UN",
  quantity: "3.2500",
  unitPrice: "15.2500",
  totalPrice: null,
  discount: null,
  icmsBase: "10.0000",
  icmsValue: null,
  ipiValue: null,
  issqnBase: null,
  issqnValue: null,
  active: true,
  createdAt: "2026-01-01T10:00:00",
  updatedAt: null,
};

describe("products api client", () => {
  it("builds product filters and keeps decimal response values as strings", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        content: [sampleProduct],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
      }),
    });

    const result = await fetchProducts(
      "token",
      { search: "  001 ", kind: "PRODUCT", active: true, page: 0, size: 10 },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(result.content[0].quantity).toBe("3.2500");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/products?search=001&kind=PRODUCT&active=true&page=0&size=10",
      expect.objectContaining({
        headers: { Authorization: "Bearer token", Accept: "application/json" },
      }),
    );
  });

  it("sends stock movement quantity as an exact decimal string", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => ({
        id: "movement-1",
        productId: "product-1",
        quantityDelta: "0.0001",
        reason: "Count correction",
        actorId: "user-1",
        occurredAt: "2026-01-01T10:00:00Z",
      }),
    });

    const movement = await createInventoryMovement(
      "token",
      "product-1",
      "0.0001",
      "Count correction",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(movement.quantityDelta).toBe("0.0001");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/products/product-1/movements",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ quantityDelta: "0.0001", reason: "Count correction" }),
      }),
    );
  });

  it("sends fiscal codes as strings without losing leading zeros", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => sampleProduct,
    });
    const request = {
      kind: "PRODUCT" as const,
      code: "001",
      description: "Original item description",
      ncm: "00012345",
      unitPrice: "15.2500",
      quantity: "1.0000",
    };

    const product = await createProduct(
      "token",
      request,
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(product.ncm).toBe("00012345");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/products",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify(request),
      }),
    );
  });

  it("imports a batch of product and service invoice lines with service quantities and verbatim descriptions", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => [
        {
          id: "line-1",
          productId: "product-1",
          kind: "PRODUCT",
          code: "001",
          description: "  Original item description  ",
          ncm: "00012345",
          cstCsosn: "010",
          cfop: "5102",
          unit: "UN",
          quantity: "2.0000",
          unitPrice: "15.2500",
          totalPrice: "30.5000",
          discount: null,
          icmsBase: "30.5000",
          icmsValue: "5.4900",
          ipiValue: null,
          issqnBase: null,
          issqnValue: null,
          actorId: "user-1",
          importedAt: "2026-01-01T10:00:00Z",
        },
        {
          id: "line-2",
          productId: "service-1",
          kind: "SERVICE",
          code: "SRV-01",
          description: "  Consulting service line  ",
          ncm: null,
          cstCsosn: null,
          cfop: null,
          unit: "HR",
          quantity: "3.5000",
          unitPrice: "100.0000",
          totalPrice: "350.0000",
          discount: null,
          icmsBase: null,
          icmsValue: null,
          ipiValue: null,
          issqnBase: "350.0000",
          issqnValue: "17.5000",
          actorId: "user-1",
          importedAt: "2026-01-01T10:00:00Z",
        },
      ],
    });

    const items = [
      {
        kind: "PRODUCT" as const,
        code: "001",
        description: "  Original item description  ",
        ncm: "00012345",
        cstCsosn: "010",
        cfop: "5102",
        unit: "UN",
        quantity: "2.0000",
        unitPrice: "15.2500",
        totalPrice: "30.5000",
      },
      {
        kind: "SERVICE" as const,
        code: "SRV-01",
        description: "  Consulting service line  ",
        unit: "HR",
        quantity: "3.5000",
        unitPrice: "100.0000",
        totalPrice: "350.0000",
        issqnBase: "350.0000",
        issqnValue: "17.5000",
      },
    ];

    const imported = await importInvoiceLines(
      "token",
      items,
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(imported).toHaveLength(2);
    expect(imported[1].kind).toBe("SERVICE");
    expect(imported[1].quantity).toBe("3.5000");
    expect(imported[1].description).toBe("  Consulting service line  ");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/products/invoice-lines",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ items }),
      }),
    );
  });

  it("supports product retrieval, update, deactivation, and invoice line history lookup", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => sampleProduct,
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleProduct, description: "Updated item description" }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ ...sampleProduct, active: false }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          content: [
            {
              id: "line-1",
              productId: "product-1",
              kind: "PRODUCT",
              code: "001",
              description: "Original item description",
              ncm: "00012345",
              cstCsosn: "010",
              cfop: "5102",
              unit: "UN",
              quantity: "3.2500",
              unitPrice: "15.2500",
              totalPrice: null,
              discount: null,
              icmsBase: "10.0000",
              icmsValue: null,
              ipiValue: null,
              issqnBase: null,
              issqnValue: null,
              actorId: "user-1",
              importedAt: "2026-01-01T10:00:00Z",
            },
          ],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        }),
      });

    const fetched = await fetchProductById(
      "token",
      "product-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(fetched.id).toBe("product-1");

    const updated = await updateProduct(
      "token",
      "product-1",
      { kind: "PRODUCT", description: "Updated item description" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(updated.description).toBe("Updated item description");

    const deactivated = await deactivateProduct(
      "token",
      "product-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(deactivated.active).toBe(false);

    const lines = await fetchInvoiceLines(
      "token",
      "product-1",
      0,
      20,
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(lines.totalElements).toBe(1);
    expect(lines.content[0].quantity).toBe("3.2500");
  });
});
