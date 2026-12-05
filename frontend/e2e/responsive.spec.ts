import { expect, test } from "@playwright/test";
import { installMockApi, loginAsAdmin, navigateViaMenu } from "./fixtures/mock-api";

const VIEWPORTS = [
  { name: "mobile", width: 375, height: 812 },
  { name: "tablet", width: 768, height: 1024 },
  { name: "desktop", width: 1280, height: 800 },
] as const;

for (const viewport of VIEWPORTS) {
  test.describe(`Responsive layout @ ${viewport.name} (${viewport.width}x${viewport.height})`, () => {
    test.use({ viewport: { width: viewport.width, height: viewport.height } });

    test("dashboard and payments render without horizontal overflow and persistent sidebar works", async ({
      page,
    }) => {
      await installMockApi(page);
      await loginAsAdmin(page);

      await expect(page.getByTestId("card-receivables")).toBeVisible();

      // Backend status block must not be rendered in the UI
      await expect(page.getByText("Status do backend")).toHaveCount(0);
      await expect(page.getByText("Aplicação")).toHaveCount(0);
      await expect(page.getByText("Banco de dados")).toHaveCount(0);

      const dashboardOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      );
      expect(dashboardOverflow).toBe(true);

      // Verify skip-to-content link points to #main-content
      const skipLink = page.getByRole("link", { name: "Pular para o conteúdo principal" });
      await expect(skipLink).toHaveAttribute("href", "#main-content");
      await expect(page.locator("#main-content")).toBeVisible();

      // Sidebar is permanently expanded across all viewports without drawer toggle or Escape collapse
      const sidebar = page.getByTestId("app-sidebar");
      await expect(sidebar).toBeVisible();
      await expect(page.getByRole("button", { name: "Abrir menu de navegação" })).toHaveCount(0);
      await expect(page.getByRole("dialog", { name: "Navegação" })).toHaveCount(0);

      await page.keyboard.press("Escape");
      await expect(sidebar).toBeVisible();

      // User account info is shown once at the top of the sidebar
      const userAccount = page.getByTestId("sidebar-user-account");
      await expect(userAccount).toHaveCount(1);
      await expect(userAccount).toBeVisible();
      await expect(userAccount).toContainText("Empresa Exemplo");
      await expect(userAccount).toContainText("admin@empresa.com.br");

      const nav = sidebar.getByRole("navigation", { name: "Navegação principal" });
      await expect(nav).toBeVisible();

      // Logout action appears once at the very bottom of the sidebar
      const logoutButton = page.getByTestId("sidebar-logout");
      await expect(logoutButton).toHaveCount(1);
      await expect(page.getByRole("button", { name: "Sair" })).toHaveCount(1);
      await expect(logoutButton).toBeVisible();

      const [accountBox, navBox, logoutBox] = await Promise.all([
        userAccount.boundingBox(),
        nav.boundingBox(),
        logoutButton.boundingBox(),
      ]);
      expect(accountBox).not.toBeNull();
      expect(navBox).not.toBeNull();
      expect(logoutBox).not.toBeNull();
      expect(accountBox!.y).toBeLessThan(navBox!.y);
      expect(logoutBox!.y).toBeGreaterThan(navBox!.y);

      // Active link is highlighted initially
      const overviewLink = nav.getByRole("link", { name: "Visão geral", exact: true });
      await expect(overviewLink).toHaveAttribute("aria-current", "page");

      // Navigate via persistent sidebar to Pagamentos and verify active state & layout persistence
      await navigateViaMenu(page, "Pagamentos");

      await expect(page).toHaveURL(/\/payments/);
      await expect(page.getByRole("heading", { name: "Pagamentos e contas de caixa" })).toBeVisible();
      await expect(sidebar).toBeVisible();
      await expect(overviewLink).not.toHaveAttribute("aria-current", "page");
      await expect(userAccount).toHaveCount(1);
      await expect(page.getByRole("button", { name: "Sair" })).toHaveCount(1);

      const paymentsOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      );
      expect(paymentsOverflow).toBe(true);
    });
  });
}
