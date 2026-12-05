import { describe, expect, it, vi } from "vitest";
import {
  buildSuggestedReminderMessage,
  fetchReminderComposeContext,
  fetchReminders,
  reminderStatusLabel,
  sendExistingReminder,
  sendWhatsAppReminder,
  validateReminderAttachmentFile,
} from "./reminders";

describe("reminders api client and helpers", () => {
  it("fetches compose context for a sale and optional installment", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        customerId: "cust-1",
        customerName: "João Silva",
        customerPhone: "(11) 99999-0001",
        normalizedWhatsAppPhone: "5511999990001",
        companyName: "Empresa Teste",
        saleId: "sale-1",
        saleDate: "2026-12-01",
        saleTotalAmount: "500.00",
        saleAllocatedAmount: "100.00",
        saleOutstandingAmount: "400.00",
        saleStatus: "PARTIALLY_PAID",
        receivableId: "rec-1",
        installmentNumber: 1,
        installmentCount: 2,
        installmentAmount: "250.00",
        installmentPaidAmount: "100.00",
        installmentOutstandingAmount: "150.00",
        installmentDueDate: "2026-12-15",
        openInstallments: [],
        suggestedMessage: "Olá, João Silva!",
        whatsappConfigured: false,
        maxAttachmentSizeBytes: 5242880,
        maxAttachmentsPerReminder: 10,
      }),
    });

    const context = await fetchReminderComposeContext(
      "token",
      "sale-1",
      "rec-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(context.normalizedWhatsAppPhone).toBe("5511999990001");
    expect(fetchMock).toHaveBeenCalledWith(
      "http://test-api/api/v1/reminders/compose?saleId=sale-1&receivableId=rec-1",
      expect.objectContaining({ cache: "no-store" }),
    );
  });

  it("sends multipart WhatsApp reminder with multiple selected attachments", async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => ({
        id: "rem-1",
        saleId: "sale-1",
        receivableId: null,
        installmentNumber: null,
        installmentCount: null,
        installmentDueDate: null,
        customerId: "cust-1",
        customerName: "João Silva",
        recipientPhone: "5511999990001",
        channel: "WHATSAPP",
        status: "SENT",
        messageContent: "Olá!",
        scheduledAt: "2026-12-04T20:00:00Z",
        sentAt: "2026-12-04T20:00:01Z",
        attemptCount: 1,
        nextAttemptAt: null,
        providerMessageId: "wamid.1",
        lastError: null,
        deduplicationKey: "WHATSAPP_MANUAL:1",
        attachments: [],
        deliveryAttempts: [],
        createdAt: "2026-12-04T20:00:00Z",
        updatedAt: "2026-12-04T20:00:01Z",
      }),
    });

    const pdf = new File(["%PDF-1.7"], "fatura.pdf", { type: "application/pdf" });
    const png = new File(["png"], "comprovante.png", { type: "image/png" });

    const created = await sendWhatsAppReminder(
      "token",
      {
        saleId: "sale-1",
        message: "Olá!",
        sendNow: true,
        files: [pdf, png],
      },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(created.status).toBe("SENT");
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(init.method).toBe("POST");
    expect(init.body).toBeInstanceOf(FormData);
    const formData = init.body as FormData;
    expect(formData.get("saleId")).toBe("sale-1");
    expect(formData.get("message")).toBe("Olá!");
    expect(formData.getAll("files")).toHaveLength(2);
  });

  it("lists reminder history with filters and triggers retry", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          content: [],
          page: 0,
          size: 15,
          totalElements: 0,
          totalPages: 0,
        }),
      })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({ id: "rem-1", status: "FAILED" }),
      });

    await fetchReminders(
      "token",
      { customerId: "cust-1", status: "FAILED", page: 0, size: 15 },
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );

    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      "http://test-api/api/v1/reminders?customerId=cust-1&status=FAILED&page=0&size=15",
      expect.objectContaining({ cache: "no-store" }),
    );

    const retried = await sendExistingReminder(
      "token",
      "rem-1",
      fetchMock as unknown as typeof fetch,
      "http://test-api/api/v1",
    );
    expect(retried.status).toBe("FAILED");
  });

  it("validates attachment formats and size limits", () => {
    expect(
      validateReminderAttachmentFile({ name: "doc.pdf", type: "application/pdf", size: 1024 }),
    ).toBeNull();
    expect(
      validateReminderAttachmentFile({ name: "foto.jpeg", type: "image/jpeg", size: 2048 }),
    ).toBeNull();
    expect(
      validateReminderAttachmentFile({ name: "img.png", type: "image/png", size: 2048 }),
    ).toBeNull();
    expect(
      validateReminderAttachmentFile({
        name: "script.exe",
        type: "application/octet-stream",
        size: 100,
      }),
    ).toContain("Formato inválido");
    expect(
      validateReminderAttachmentFile(
        { name: "grande.pdf", type: "application/pdf", size: 6 * 1024 * 1024 },
        5 * 1024 * 1024,
      ),
    ).toContain("excede o limite");
  });

  it("formats suggested reminder messages and status labels", () => {
    const message = buildSuggestedReminderMessage({
      customerName: "Carlos",
      amount: "1250.50",
      dueDate: "2026-12-20",
      companyName: "Empresa XPTO",
    });
    expect(message).toContain("Olá, Carlos!");
    expect(message).toContain("Valor pendente: R$ 1.250,50");
    expect(message).toContain("Vencimento: 20/12/2026");
    expect(message).toContain("Empresa XPTO");

    expect(reminderStatusLabel("DRAFT")).toBe("Rascunho");
    expect(reminderStatusLabel("SENT")).toBe("Enviado");
    expect(reminderStatusLabel("DELIVERED")).toBe("Entregue");
    expect(reminderStatusLabel("READ")).toBe("Lido");
    expect(reminderStatusLabel("FAILED")).toBe("Falhou");
  });
});
