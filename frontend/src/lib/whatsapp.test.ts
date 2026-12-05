import { describe, expect, it, vi } from "vitest";
import {
  buildSaleWhatsAppPreset,
  fetchWhatsAppIntegration,
  fetchWhatsAppSetupStatus,
  sanitizeWhatsAppCompanyError,
  sendWhatsAppDocumentMessage,
  sendWhatsAppTextMessage,
  validateWhatsAppAttachmentFile,
  verifyWhatsAppConnection,
  WHATSAPP_UNAVAILABLE_MESSAGE,
  whatsappIntegrationStatusLabel,
  whatsappMessageStatusLabel,
} from "./whatsapp";

describe("whatsapp client library", () => {
  it("validates PDF and image attachment formats and sizes", () => {
    expect(
      validateWhatsAppAttachmentFile(
        { name: "comprovante.pdf", type: "application/pdf", size: 1024 },
        "DOCUMENT",
      ),
    ).toBeNull();
    expect(
      validateWhatsAppAttachmentFile(
        { name: "script.exe", type: "application/octet-stream", size: 1024 },
        "DOCUMENT",
      ),
    ).toContain("Formato inválido");
    expect(
      validateWhatsAppAttachmentFile(
        { name: "foto.png", type: "image/png", size: 6 * 1024 * 1024 },
        "IMAGE",
      ),
    ).toContain("5 MB");
    expect(
      validateWhatsAppAttachmentFile(
        { name: "foto.jpg", type: "image/jpeg", size: 1024 },
        "IMAGE",
      ),
    ).toBeNull();
  });

  it("maps Portuguese status labels and builds sale message presets", () => {
    expect(whatsappIntegrationStatusLabel("CONNECTED")).toBe("Conectado");
    expect(whatsappMessageStatusLabel("DELIVERED")).toBe("Entregue");
    expect(whatsappMessageStatusLabel("READ")).toBe("Lido");

    const statement = buildSaleWhatsAppPreset(
      {
        id: "12345678-1111-1111-1111-111111111111",
        customerName: "Maria Silva",
        saleDate: "2026-12-04",
        totalAmount: "200.00",
        allocatedAmount: "50.00",
        outstandingAmount: "150.00",
        receivables: [],
      },
      "SALES_STATEMENT",
    );
    expect(statement).toContain("Maria Silva");
    expect(statement).toContain("#12345678");
  });

  it("calls integration, text, and document endpoints with bearer token", async () => {
    const fetchMock = vi.fn(async () =>
      new Response(
        JSON.stringify({
          status: "CONNECTED",
          connected: true,
          businessAccountId: "waba-1",
          phoneNumberId: "pn-1",
          displayPhoneNumber: "+5511999990000",
          verifiedName: "Alpha",
          connectedAt: null,
          updatedAt: null,
          disconnectedAt: null,
          lastError: null,
          serverConfigured: true,
          embeddedSignupAppId: "app-1",
          embeddedSignupConfigId: "cfg-1",
          graphApiVersion: "v24.0",
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      ),
    );

    const integration = await fetchWhatsAppIntegration(
      "jwt-token",
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );
    expect(integration.connected).toBe(true);
    expect(fetchMock).toHaveBeenCalledWith(
      "http://localhost:8080/api/v1/whatsapp/integration",
      expect.objectContaining({ cache: "no-store" }),
    );

    await sendWhatsAppTextMessage(
      "jwt-token",
      {
        customerId: "cust-1",
        text: "Olá",
        idempotencyKey: "idem-1",
      },
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );

    await sendWhatsAppDocumentMessage(
      "jwt-token",
      {
        customerId: "cust-1",
        saleId: "sale-1",
        purpose: "SALES_STATEMENT",
        idempotencyKey: "idem-2",
        useLatestSalePdf: true,
      },
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it("queries setup status, verifies connection, and sanitizes internal server errors", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            platformConfigured: false,
            embeddedSignupEnabled: false,
            companyConnected: false,
            connectionStatus: "NOT_CONNECTED",
            embeddedSignupAppId: null,
            embeddedSignupConfigId: null,
            graphApiVersion: "v24.0",
            displayPhoneNumber: null,
            verifiedName: null,
            businessAccountId: null,
            businessAccountName: null,
            businessAccountStatus: null,
            webhookSubscribed: false,
            connectedAt: null,
            lastVerifiedAt: null,
            capabilities: {
              textMessages: false,
              pdfDocuments: false,
              images: false,
              approvedTemplates: false,
              approvedTemplateCount: 0,
            },
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            status: "CONNECTED",
            connected: true,
            businessAccountId: "waba-1",
            phoneNumberId: "pn-1",
            displayPhoneNumber: "+5511999990000",
            verifiedName: "Alpha",
            connectedAt: null,
            updatedAt: null,
            disconnectedAt: null,
            lastError: null,
            serverConfigured: true,
            embeddedSignupAppId: "app-1",
            embeddedSignupConfigId: "cfg-1",
            graphApiVersion: "v24.0",
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      );

    const setup = await fetchWhatsAppSetupStatus(
      "jwt-token",
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );
    expect(setup.connectionStatus).toBe("NOT_CONNECTED");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://localhost:8080/api/v1/whatsapp/setup/status",
      expect.objectContaining({ cache: "no-store" }),
    );

    const verified = await verifyWhatsAppConnection(
      "jwt-token",
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );
    expect(verified.connected).toBe(true);
    expect(fetchMock).toHaveBeenCalledWith(
      "http://localhost:8080/api/v1/whatsapp/integration/verify",
      expect.objectContaining({ method: "POST" }),
    );

    expect(
      sanitizeWhatsAppCompanyError("Set APP_WHATSAPP_META_APP_ID on the server"),
    ).toBe(WHATSAPP_UNAVAILABLE_MESSAGE);
    expect(sanitizeWhatsAppCompanyError("Configuração Meta pendente no servidor")).toBe(
      WHATSAPP_UNAVAILABLE_MESSAGE,
    );
  });
});
