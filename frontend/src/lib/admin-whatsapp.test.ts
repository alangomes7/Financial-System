import { describe, expect, it, vi } from "vitest";
import { fetchAdminWhatsAppPlatformStatus } from "./admin-whatsapp";

describe("admin whatsapp client", () => {
  it("fetches masked platform WhatsApp diagnostic status", async () => {
    const fetchMock = vi.fn(async () =>
      new Response(
        JSON.stringify({
          platformReady: true,
          platformConfigured: true,
          metaAppIdConfigured: true,
          metaAppSecretConfigured: true,
          embeddedSignupEnabled: true,
          embeddedSignupConfigIdConfigured: true,
          webhookConfigured: true,
          webhookVerifyTokenConfigured: true,
          tokenEncryptionConfigured: true,
          tokenEncryptionStatus: "CONFIGURED",
          graphApiVersion: "v24.0",
          webhookCallbackPath: "/api/v1/whatsapp/webhook",
          connectedCompaniesCount: 2,
          requirements: [],
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      ),
    );

    const status = await fetchAdminWhatsAppPlatformStatus(
      "admin-jwt",
      fetchMock as unknown as typeof fetch,
      "http://localhost:8080/api/v1",
    );

    expect(status.platformReady).toBe(true);
    expect(status.connectedCompaniesCount).toBe(2);
    expect(fetchMock).toHaveBeenCalledWith(
      "http://localhost:8080/api/v1/admin/platform/whatsapp/status",
      expect.objectContaining({ cache: "no-store" }),
    );
  });
});
