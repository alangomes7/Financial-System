import { describe, it, expect, vi } from "vitest";
import {
  fetchCustomers,
  fetchCustomerById,
  createCustomer,
  updateCustomer,
  deactivateCustomer,
  Customer,
} from "./customers";

describe("customers api client", () => {
  const sampleCustomer: Customer = {
    id: "cust-1",
    colaborador: "Maria Silva",
    numeroContato: "(11) 99999-8888",
    cpf: "52998224725",
    rg: "12.345.678-9",
    emailGoogleDrive: "maria@gmail.com",
    cep: "12345-678",
    rua: "Rua das Flores",
    numeroEndereco: "123",
    complemento: null,
    bairro: "Centro",
    cidade: "São Paulo",
    uf: "SP",
    ctf: null,
    criatorio: null,
    active: true,
    createdAt: "2026-01-01T10:00:00",
    updatedAt: "2026-01-01T10:00:00",
  };

  it("fetchCustomers builds query parameters and passes bearer token", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        content: [sampleCustomer],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    });

    const page = await fetchCustomers(
      "token-123",
      { search: " Beta ", active: true, page: 0, size: 20, sort: "colaborador,asc" },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(page.totalElements).toBe(1);
    expect(page.content[0].colaborador).toBe("Maria Silva");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/customers?search=Beta&active=true&page=0&size=20&sort=colaborador%2Casc",
      expect.objectContaining({
        cache: "no-store",
      }),
    );
    expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get("Authorization")).toBe(
      "Bearer token-123",
    );
  });

  it("fetchCustomerById retrieves customer details", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => sampleCustomer,
    });

    const customer = await fetchCustomerById(
      "token-123",
      "cust-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(customer.id).toBe("cust-1");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/customers/cust-1",
      expect.objectContaining({
        cache: "no-store",
      }),
    );
    expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get("Authorization")).toBe(
      "Bearer token-123",
    );
  });

  it("createCustomer posts payload and returns created customer", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => sampleCustomer,
    });

    const created = await createCustomer(
      "token-123",
      {
        colaborador: "Maria Silva",
        numeroContato: "11999998888",
        cpf: "52998224725",
        rg: "12.345.678-9",
        emailGoogleDrive: "maria@gmail.com",
        cep: "12345-678",
        rua: "Rua das Flores",
        numeroEndereco: "123",
        bairro: "Centro",
        cidade: "São Paulo",
        uf: "SP",
      },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(created.colaborador).toBe("Maria Silva");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/customers",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({
          colaborador: "Maria Silva",
          numeroContato: "11999998888",
          cpf: "52998224725",
          rg: "12.345.678-9",
          emailGoogleDrive: "maria@gmail.com",
          cep: "12345-678",
          rua: "Rua das Flores",
          numeroEndereco: "123",
          bairro: "Centro",
          cidade: "São Paulo",
          uf: "SP",
        }),
      }),
    );
  });

  it("updateCustomer sends PUT request and returns updated customer", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ ...sampleCustomer, colaborador: "Empresa Beta S/A" }),
    });

    const updated = await updateCustomer(
      "token-123",
      "cust-1",
      {
        colaborador: "Empresa Beta S/A",
        numeroContato: "11999998888",
        cpf: "52998224725",
        rg: "12.345.678-9",
        emailGoogleDrive: "maria@gmail.com",
        cep: "12345-678",
        rua: "Rua das Flores",
        numeroEndereco: "123",
        bairro: "Centro",
        cidade: "São Paulo",
        uf: "SP",
      },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(updated.colaborador).toBe("Empresa Beta S/A");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/customers/cust-1",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify({
          colaborador: "Empresa Beta S/A",
          numeroContato: "11999998888",
          cpf: "52998224725",
          rg: "12.345.678-9",
          emailGoogleDrive: "maria@gmail.com",
          cep: "12345-678",
          rua: "Rua das Flores",
          numeroEndereco: "123",
          bairro: "Centro",
          cidade: "São Paulo",
          uf: "SP",
        }),
      }),
    );
  });

  it("deactivateCustomer sends DELETE request and returns deactivated customer", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ ...sampleCustomer, active: false }),
    });

    const deactivated = await deactivateCustomer(
      "token-123",
      "cust-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(deactivated.active).toBe(false);
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/customers/cust-1",
      expect.objectContaining({
        method: "DELETE",
      }),
    );
  });
});
