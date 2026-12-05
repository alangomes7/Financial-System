import { expect, test } from "@playwright/test";
import {
  createInitialMockState,
  installMockApi,
  loginAsCompany,
} from "./fixtures/mock-api";

test.describe("Authentication and Financial Dashboard", () => {
  test("redirects unauthenticated user to /login, shows error on invalid credentials, and logs in", async ({
    page,
  }) => {
    await installMockApi(page);

    await page.goto("/");
    await expect(page).toHaveURL(/\/login/);

    await page.getByLabel(/e-mail/i).fill("wrong@empresa.com.br");
    await page.getByLabel(/senha/i).fill("wrongpass");
    await page.getByRole("button", { name: /entrar/i }).click();
    await expect(
      page.getByRole("alert").filter({ hasText: "Credenciais inválidas" }),
    ).toBeVisible();

    await page.getByLabel(/e-mail/i).fill("admin@empresa.com.br");
    await page.getByLabel(/senha/i).fill("Admin@123");
    await page.getByRole("button", { name: /entrar/i }).click();

    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole("heading", { name: "Visão geral" })).toBeVisible();
  });

  test("renders dashboard cards matching backend reports and updates cash flow with date-range filters", async ({
    page,
  }) => {
    await installMockApi(page);
    await loginAsCompany(page);

    // Cards must match backend reconciliation, overdue items, and cash accounts + all-time net movement
    await expect(page.getByTestId("card-receivables")).toContainText("R$ 1.500,00");
    await expect(page.getByTestId("card-payables")).toContainText("R$ 700,00");
    // Overdue = 500 receivable + 300 payable = 800
    await expect(page.getByTestId("card-overdue")).toContainText("R$ 800,00");
    // Cash position = 1000 opening + 2500 all-time net = 3500
    await expect(page.getByTestId("card-cash-position")).toContainText("R$ 3.500,00");

    // Current period cash flow
    await expect(page.getByTestId("cashflow-inflows")).toContainText("R$ 1.800,00");
    await expect(page.getByTestId("cashflow-outflows")).toContainText("R$ 600,00");
    await expect(page.getByTestId("cashflow-net")).toContainText("R$ 1.200,00");

    // Invalid date range validation
    await page.getByLabel("De", { exact: true }).fill("2026-10-31");
    await page.getByLabel("Até", { exact: true }).fill("2026-10-01");
    await page.getByRole("button", { name: "Aplicar" }).click();
    await expect(
      page
        .getByRole("alert")
        .filter({ hasText: "A data final deve ser igual ou posterior à data inicial." }),
    ).toBeVisible();

    // Valid custom date range matches backend report for 2026-10-01..2026-10-31
    await page.getByLabel("De", { exact: true }).fill("2026-10-01");
    await page.getByLabel("Até", { exact: true }).fill("2026-10-31");
    await page.getByRole("button", { name: "Aplicar" }).click();

    await expect(page.getByTestId("cashflow-inflows")).toContainText("R$ 2.200,00");
    await expect(page.getByTestId("cashflow-outflows")).toContainText("R$ 900,00");
    await expect(page.getByTestId("cashflow-net")).toContainText("R$ 1.300,00");

    // Metric definitions section expands cleanly
    await page.getByText("Definições dos indicadores e semântica de datas").click();
    await expect(
      page.getByText("Relatório de reconciliação (/api/v1/finance/reconciliation).").first(),
    ).toBeVisible();
  });

  test("handles API failure gracefully and recovers via retry button", async ({ page }) => {
    const state = createInitialMockState();
    state.failReconciliationOnce = true;
    await installMockApi(page, state);
    await loginAsCompany(page);

    await expect(
      page.getByRole("alert").filter({ hasText: "Serviço temporariamente indisponível" }),
    ).toBeVisible();
    await page.getByRole("button", { name: "Tentar novamente" }).click();
    await expect(page.getByTestId("card-receivables")).toContainText("R$ 1.500,00");
  });

  test("logs out from sidebar on a secondary route and hides sidebar on /login", async ({
    page,
  }) => {
    await installMockApi(page);
    await loginAsCompany(page);

    const nav = page.getByRole("navigation", { name: "Navegação principal" });
    await nav.getByRole("link", { name: "Clientes", exact: true }).click();
    await expect(page).toHaveURL(/\/customers/);
    await expect(page.getByTestId("app-sidebar")).toBeVisible();
    await expect(page.getByTestId("sidebar-user-account")).toBeVisible();
    await expect(page.getByTestId("sidebar-logout")).toBeVisible();

    await page.getByTestId("sidebar-logout").click();
    await expect(page).toHaveURL(/\/login/);
    await expect(page.getByTestId("app-sidebar")).toHaveCount(0);
  });
});
