import { expect, test } from "@playwright/test";
import { installMockApi, loginAsAdmin } from "./fixtures/mock-api";

test.describe("Core Financial Workflows & Confirmation Dialogs", () => {
  test("customer workflow: create and deactivate with accessible confirmation dialog", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    await page.getByRole("link", { name: "Clientes" }).click();
    await expect(page).toHaveURL(/\/customers/);
    await expect(page.getByText("Maria Silva")).toBeVisible();
    await page.getByRole("button", { name: "Novo Cliente" }).click();

    await page.getByLabel("Nome completo *").fill("Ana Souza");
    await page.getByLabel("CPF *").fill("98765432100");
    await page.getByLabel("RG *").fill("1234567");
    await page.getByLabel(/E-mail Google Drive/).fill("ana@example.com");
    await page.getByLabel("Telefone *").fill("11988887777");
    await page.getByLabel("CEP *").fill("01000-000");
    await page.getByLabel("Rua *").fill("Rua Central");
    await page.getByLabel("Número do endereço *").fill("10");
    await page.getByLabel("Bairro *").fill("Centro");
    await page.getByLabel("Cidade *").fill("São Paulo");
    await page.getByLabel("UF *").fill("SP");
    await page.getByRole("button", { name: "Salvar Cliente" }).click();

    await expect(page.getByText("Cliente cadastrado com sucesso.")).toBeVisible();
    await expect(page.getByText("Ana Souza")).toBeVisible();
    expect(state.customers[0].colaborador).toBe("Ana Souza");

    // Open deactivation confirmation dialog and cancel with Escape
    await page.getByRole("button", { name: "Desativar" }).first().click();
    const dialog = page.getByRole("alertdialog");
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText("Ana Souza");
    await page.keyboard.press("Escape");
    await expect(dialog).toBeHidden();

    // Re-open and confirm deactivation
    await page.getByRole("button", { name: "Desativar" }).first().click();
    await expect(dialog).toBeVisible();
    await dialog.getByRole("button", { name: "Desativar cliente" }).click();
    await expect(dialog).toBeHidden();
  });

  test("supplier workflow: create and deactivate with accessible confirmation dialog", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    await page.getByRole("link", { name: "Fornecedores" }).click();
    await expect(page).toHaveURL(/\/suppliers/);
    await expect(page.getByText("Fornecedor Alpha Ltda")).toBeVisible();
    await page.getByRole("button", { name: "Novo Fornecedor" }).click();
    await page.getByLabel("Razão social *").fill("Fornecedor Beta Ltda");
    await page.getByRole("button", { name: "Salvar Fornecedor" }).click();

    await expect(page.getByText("Fornecedor cadastrado com sucesso.")).toBeVisible();
    await expect(page.getByText("Fornecedor Beta Ltda")).toBeVisible();
    expect(state.suppliers[0].legalName).toBe("Fornecedor Beta Ltda");
    await page.getByRole("button", { name: "Desativar" }).first().click();
    const dialog = page.getByRole("alertdialog");
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText("Fornecedor Beta Ltda");
    await dialog.getByRole("button", { name: "Desativar fornecedor" }).click();
    await expect(dialog).toBeHidden();
  });

  test("product workflow: create and deactivate through accessible dialogs", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    let nativeDialogTriggered = false;
    page.on("dialog", () => {
      nativeDialogTriggered = true;
    });

    await page.getByRole("link", { name: "Produtos" }).click();
    await expect(page).toHaveURL(/\/products/);
    await expect(page.getByText("Ração Premium 20kg")).toBeVisible();
    await page.getByRole("button", { name: "Novo item" }).click();
    await page
      .getByRole("textbox", { name: "Descrição", exact: true })
      .fill("Produto de teste E2E");
    await page.getByRole("button", { name: "Salvar item" }).click();

    await expect(page.getByText("Item cadastrado.")).toBeVisible();
    await expect(
      page.getByRole("heading", { name: "Produto de teste E2E", exact: true }),
    ).toBeVisible();
    expect(state.products[0].description).toBe("Produto de teste E2E");
    await page.getByRole("button", { name: "Desativar" }).first().click();
    const dialog = page.getByRole("alertdialog");
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText("Produto de teste E2E");
    await dialog.getByRole("button", { name: "Desativar item" }).click();
    await expect(dialog).toBeHidden();
    expect(nativeDialogTriggered).toBe(false);
  });

  test("sales workflow: register a sale and generate the receivable schedule", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    await page.getByRole("link", { name: "Vendas" }).click();
    await expect(page.getByRole("heading", { name: "Vendas e Faturamento" })).toBeVisible();
    await page.getByRole("button", { name: "Nova venda" }).click();

    await page.getByLabel(/Cliente ativo/i).selectOption("cust-1");
    await page.getByLabel(/Produto ou serviço/i).selectOption("prod-1");
    await page.getByRole("button", { name: "Registrar venda" }).click();

    await expect(page.getByText("Venda confirmada e títulos a receber gerados.")).toBeVisible();
    await expect(page.getByRole("heading", { name: /Maria Silva \(CPF/ })).toBeVisible();
    expect(state.sales).toHaveLength(1);
    expect(state.sales[0].status).toBe("PENDING");
    expect(state.sales[0].receivables).toHaveLength(1);
  });

  test("expense workflow: record an expense and create its payable", async ({ page }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    await page.getByRole("link", { name: "Despesas" }).click();
    await expect(page.getByRole("heading", { name: "Despesas" })).toBeVisible();
    await page.getByRole("button", { name: "Nova despesa" }).click();

    await page.getByLabel("Descrição *").fill("Material de escritório");
    await page.getByLabel("Valor (R$) *").fill("125.50");
    await page.getByLabel("Data de emissão *").fill("2026-11-27");
    await page.getByLabel("Data de vencimento *").fill("2026-12-10");
    await page.getByRole("button", { name: "Salvar despesa" }).click();

    await expect(page.getByText("Despesa registrada e conta(s) a pagar gerada(s).")).toBeVisible();
    await expect(page.getByRole("heading", { name: "Material de escritório" })).toBeVisible();
    await expect(page.getByText("Contas a pagar vinculadas (1)")).toBeVisible();
    expect(state.expenses).toHaveLength(1);
    expect(state.payables[0].expenseDescription).toBe("Material de escritório");
  });

  test("payments and cash accounts workflow: post payment, reverse with dialog, manage accounts", async ({
    page,
  }) => {
    const state = await installMockApi(page);
    await loginAsAdmin(page);

    await page.getByRole("link", { name: "Pagamentos" }).click();
    await expect(page).toHaveURL(/\/payments/);
    await expect(page.getByText("Saldos conciliados")).toBeVisible();
    await expect(page.getByText("PIX-2026-001")).toBeVisible();

    // Post a new receipt payment
    await page.getByRole("button", { name: "+ Registrar pagamento" }).click();
    const postDialog = page.getByRole("dialog", { name: "Registrar pagamento" });
    await expect(postDialog).toBeVisible();

    await postDialog.getByLabel(/Título a receber/i).selectOption("rec-1");
    await expect(postDialog.getByLabel(/Valor \(R\$\)/i)).toHaveValue("500.00");
    await postDialog.getByLabel(/Referência/i).fill("PIX-E2E-999");
    await postDialog.getByRole("button", { name: "Salvar pagamento" }).click();

    await expect(postDialog).toBeHidden();
    await expect(page.getByText("PIX-E2E-999")).toBeVisible();
    expect(state.lastIdempotencyKeys.length).toBeGreaterThan(0);

    // Open payment details and reverse via confirmation dialog
    await page.getByRole("button", { name: "Detalhes" }).first().click();
    const detailDialog = page.getByRole("dialog", { name: "Detalhes do pagamento" });
    await expect(detailDialog).toBeVisible();

    await detailDialog.getByLabel(/Motivo do estorno/i).fill("Lançamento incorreto");
    await detailDialog.getByRole("button", { name: "Estornar pagamento" }).click();

    const confirmReverse = page.getByRole("alertdialog");
    await expect(confirmReverse).toBeVisible();
    await confirmReverse.getByRole("button", { name: "Confirmar estorno" }).click();
    await expect(confirmReverse).toBeHidden();
    await expect(detailDialog).toContainText("Estornado");
    await detailDialog.getByRole("button", { name: "Fechar" }).click();

    // Switch to Cash Accounts tab, create account, and deactivate via confirmation dialog
    await page.getByRole("tab", { name: /Contas de caixa/i }).click();
    await expect(page.getByRole("cell", { name: "Conta Corrente Principal" })).toBeVisible();

    await page.getByRole("button", { name: "+ Nova conta de caixa" }).click();
    const accountDialog = page.getByRole("dialog", { name: "Nova conta de caixa" });
    await accountDialog.getByLabel(/Nome da conta/i).fill("Caixa Loja");
    await accountDialog.getByRole("button", { name: "Salvar conta" }).click();
    await expect(accountDialog).toBeHidden();
    await expect(page.getByText("Caixa Loja")).toBeVisible();

    await page.getByRole("button", { name: "Desativar" }).last().click();
    const confirmDeactivate = page.getByRole("alertdialog");
    await expect(confirmDeactivate).toBeVisible();
    await confirmDeactivate.getByRole("button", { name: "Desativar conta" }).click();
    await expect(confirmDeactivate).toBeHidden();
  });
});
