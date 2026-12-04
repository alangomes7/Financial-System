package br.com.financial.company;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class CompanyDefaultsInitializer {

  private final JdbcTemplate jdbcTemplate;

  public CompanyDefaultsInitializer(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public void seedDefaultsForCompany(UUID companyId, UUID actorAccountId) {
    seedExpenseCategories(companyId, actorAccountId);
    seedCashAccounts(companyId, actorAccountId);
    seedReminderRules(companyId);
  }

  private void seedExpenseCategories(UUID companyId, UUID actorAccountId) {
    Object[][] categories = {
      {"Aluguel", "Aluguel de imóveis e espaços operacionais"},
      {"Energia e Água", "Contas de energia elétrica, água e saneamento"},
      {"Internet e Telefonia", "Serviços de internet, telefonia e comunicação"},
      {"Fornecedores e Insumos", "Compras de insumos, materiais e mercadorias"},
      {"Serviços Terceirizados", "Serviços profissionais, contabilidade e consultorias"},
      {"Impostos e Taxas", "Tributos, licenças e taxas operacionais"},
      {"Manutenção", "Manutenção de equipamentos, veículos e instalações"},
      {"Outras Despesas", "Despesas operacionais diversas"}
    };
    for (Object[] row : categories) {
      jdbcTemplate.update(
          """
          INSERT INTO expense_categories (id, company_id, name, description, is_active, created_by)
          VALUES (?, ?, ?, ?, TRUE, ?)
          """,
          UUID.randomUUID(),
          companyId,
          row[0],
          row[1],
          actorAccountId);
    }
  }

  private void seedCashAccounts(UUID companyId, UUID actorAccountId) {
    Object[][] accounts = {
      {"Caixa Geral", "CASH_BOX"},
      {"Conta Bancária Principal", "BANK_ACCOUNT"},
      {"Conta PIX Principal", "PIX_ACCOUNT"}
    };
    for (Object[] row : accounts) {
      jdbcTemplate.update(
          """
          INSERT INTO cash_accounts (id, company_id, name, channel_type, opening_balance, is_active, created_by)
          VALUES (?, ?, ?, ?, 0.00, TRUE, ?)
          """,
          UUID.randomUUID(),
          companyId,
          row[0],
          row[1],
          actorAccountId);
    }
  }

  private void seedReminderRules(UUID companyId) {
    Object[][] rules = {
      {"3 dias antes do vencimento", -3, "BEFORE_DUE", "EMAIL"},
      {"No dia do vencimento", 0, "DUE_DATE", "EMAIL"},
      {"3 dias em atraso", 3, "OVERDUE", "EMAIL"},
      {"7 dias em atraso", 7, "OVERDUE", "EMAIL"}
    };
    for (Object[] row : rules) {
      jdbcTemplate.update(
          """
          INSERT INTO reminder_rules (id, company_id, name, day_offset, event_type, channel, enabled)
          VALUES (?, ?, ?, ?, ?, ?, TRUE)
          """,
          UUID.randomUUID(),
          companyId,
          row[0],
          row[1],
          row[2],
          row[3]);
    }
  }
}
