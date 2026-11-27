import { describe, it, expect, vi } from "vitest";
import {
  createSupplier,
  deactivateSupplier,
  fetchSupplierById,
  fetchSuppliers,
  Supplier,
  updateSupplier,
} from "./suppliers";

describe("suppliers api client", () => {
  const sampleSupplier: Supplier = {
    id: "supplier-1",
    legalName: "Supplier Ltda.",
    tradeName: "Supplier Store",
    taxDocument: "11222333000181",
    contactName: "Joana Silva",
    email: "compras@example.com",
    phone: "(11) 99999-8888",
    cep: "01310-100",
    street: "Av. Paulista",
    addressNumber: "1000",
    complement: null,
    neighborhood: "Bela Vista",
    city: "São Paulo",
    state: "SP",
    bankName: "Banco Exemplo",
    bankBranch: "1234",
    bankAccount: "98765-0",
    pixKey: "compras@example.com",
    preferredPaymentMethod: "PIX",
    defaultPaymentTermDays: 30,
    notes: null,
    active: true,
    createdAt: "2026-01-01T10:00:00",
    updatedAt: "2026-01-01T10:00:00",
  };

  it("fetchSuppliers builds query parameters and passes the bearer token", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        content: [sampleSupplier],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
      }),
    });

    const page = await fetchSuppliers(
      "token-123",
      { search: " Alpha ", active: true, page: 0, size: 10, sort: "legalName,asc" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(page.content[0].legalName).toBe("Supplier Ltda.");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/suppliers?search=Alpha&active=true&page=0&size=10&sort=legalName%2Casc",
      expect.objectContaining({
        headers: {
          Authorization: "Bearer token-123",
          Accept: "application/json",
        },
      }),
    );
  });

  it("fetchSupplierById retrieves supplier details", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => sampleSupplier,
    });

    const supplier = await fetchSupplierById(
      "token-123",
      "supplier-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(supplier.id).toBe("supplier-1");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/suppliers/supplier-1",
      expect.objectContaining({
        headers: {
          Authorization: "Bearer token-123",
          Accept: "application/json",
        },
      }),
    );
  });

  it("createSupplier posts the supplied fields", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => sampleSupplier,
    });
    const request = {
      legalName: "Supplier Ltda.",
      taxDocument: "11.222.333/0001-81",
      email: "compras@example.com",
    };

    const supplier = await createSupplier(
      "token-123",
      request,
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(supplier.legalName).toBe("Supplier Ltda.");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/suppliers",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify(request),
      }),
    );
  });

  it("updateSupplier sends a PUT request", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ ...sampleSupplier, legalName: "Updated Supplier Ltda." }),
    });

    const updated = await updateSupplier(
      "token-123",
      "supplier-1",
      { legalName: "Updated Supplier Ltda." },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(updated.legalName).toBe("Updated Supplier Ltda.");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/suppliers/supplier-1",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify({ legalName: "Updated Supplier Ltda." }),
      }),
    );
  });

  it("deactivateSupplier sends a DELETE request", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ ...sampleSupplier, active: false }),
    });

    const deactivated = await deactivateSupplier(
      "token-123",
      "supplier-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(deactivated.active).toBe(false);
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/suppliers/supplier-1",
      expect.objectContaining({ method: "DELETE" }),
    );
  });
});
