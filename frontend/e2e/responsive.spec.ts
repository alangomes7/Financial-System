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

    test("dashboard and payments render without horizontal overflow and drawer navigation works", async ({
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

      // Drawer trigger works across all viewports and closes with Escape
      const menuButton = page.getByRole("button", { name: "Abrir menu de navegação" });
      await expect(menuButton).toBeVisible();
      await menuButton.click();
      const drawer = page.getByRole("dialog", { name: "Navegação" });
      await expect(drawer).toBeVisible();
      await page.keyboard.press("Escape");
      await expect(drawer).toBeHidden();

      // Re-open drawer and navigate to Pagamentos
      await navigateViaMenu(page, "Pagamentos");

      await expect(page).toHaveURL(/\/payments/);
      await expect(page.getByRole("heading", { name: "Pagamentos e contas de caixa" })).toBeVisible();

      const paymentsOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      );
      expect(paymentsOverflow).toBe(true);
    });
  });
}
