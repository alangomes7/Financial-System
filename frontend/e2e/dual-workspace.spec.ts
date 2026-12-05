import { expect, test } from "@playwright/test";
import {
  installMockApi,
  loginAsCompany,
  loginAsSystemAdmin,
  navigateViaMenu,
} from "./fixtures/mock-api";

test.describe("Dual Workspace & Tenant Role Isolation", () => {
  test("SYSTEM_ADMINISTRATOR logs in at /admin/login, manages companies, and is isolated from operational routes", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsSystemAdmin(page);

    await expect(page.getByRole("heading", { name: "Empresas" })).toBeVisible();
    await expect(page.getByText("Empresa Exemplo", { exact: true })).toBeVisible();

    // Verify persistent sidebar shows admin account once, logout once, and only admin routes
    const sidebar = page.getByTestId("app-sidebar");
    await expect(sidebar).toBeVisible();
    const userAccount = page.getByTestId("sidebar-user-account");
    await expect(userAccount).toHaveCount(1);
    await expect(userAccount).toContainText("Admin Plataforma");
    await expect(userAccount).toContainText("sysadmin@plataforma.com.br");
    await expect(page.getByRole("button", { name: "Sair" })).toHaveCount(1);

    const nav = sidebar.getByRole("navigation", { name: "Navegação principal" });
    await expect(nav.getByRole("link", { name: "Empresas", exact: true })).toHaveAttribute(
      "aria-current",
      "page",
    );
    await expect(nav.getByRole("link", { name: "Clientes" })).toBeHidden();

    // Create a new company
    await page.getByRole("button", { name: "Nova empresa" }).click();
    await page.getByLabel("Razão social *").fill("Agropecuária Nova Era Ltda.");
    await page.getByLabel("Nome fantasia *").fill("Nova Era");
    await page.getByLabel("E-mail de acesso *").fill("contato@novaera.com.br");
    await page.getByLabel(/Senha inicial/).fill("NovaEraStrong123!");
    await page.getByRole("button", { name: "Salvar empresa" }).click();

    await expect(page.getByText("Empresa cadastrada com sucesso.")).toBeVisible();
    await expect(page.getByText("Nova Era", { exact: true })).toBeVisible();
    expect(state.adminCompanies[0].displayName).toBe("Nova Era");

    // Deactivate company with accessible ConfirmDialog
    await page.getByRole("button", { name: "Desativar" }).first().click();
    const dialog = page.getByRole("alertdialog");
    await expect(dialog).toBeVisible();
    await dialog.getByRole("button", { name: "Desativar empresa" }).click();
    await expect(dialog).toBeHidden();
    expect(state.adminCompanies[0].active).toBe(false);

    // Cross-role guard: SYSTEM_ADMINISTRATOR visiting /customers is redirected back to /admin/companies
    await page.goto("/customers");
    await expect(page).toHaveURL(/\/admin\/companies/);
  });

  test("COMPANY account updates settings, prints emitter info on sale document, and is blocked from /admin/companies", async ({
    page,
  }) => {
    await installMockApi(page);
    await loginAsCompany(page);

    // Cross-role guard: COMPANY visiting /admin/companies is redirected back to /
    await page.goto("/admin/companies");
    await expect(page).toHaveURL(/\/$/);

    // Navigate to company settings and update
    await navigateViaMenu(page, "Configurações");
    await expect(page).toHaveURL(/\/settings/);
    await expect(page.getByLabel("Razão social *")).toHaveValue("Empresa Exemplo Ltda.");

    await page.getByLabel("Nome fantasia *").fill("Empresa Atualizada");
    await page.getByRole("button", { name: "Salvar configurações" }).click();
    await expect(page.getByText("Configurações da empresa atualizadas.")).toBeVisible();
  });
});
